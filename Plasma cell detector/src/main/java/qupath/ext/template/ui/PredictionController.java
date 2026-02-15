package qupath.ext.template.ui;

import ai.djl.Device;
import ai.djl.MalformedModelException;
import ai.djl.engine.Engine;
import ai.djl.inference.Predictor;
import ai.djl.modality.cv.Image;
import ai.djl.modality.cv.ImageFactory;
import ai.djl.modality.cv.output.BoundingBox;
import ai.djl.modality.cv.output.DetectedObjects;
import ai.djl.modality.cv.translator.YoloV8Translator;
import ai.djl.repository.zoo.Criteria;
import ai.djl.repository.zoo.ModelNotFoundException;
import ai.djl.repository.zoo.ZooModel;
import ai.djl.translate.TranslateException;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qupath.ext.template.djl.Yolo11Translator;
import qupath.ext.template.errorHandling.ErrorHandling;
import qupath.fx.dialogs.Dialogs;
import qupath.fx.dialogs.FileChoosers;
import qupath.lib.gui.QuPathGUI;
import qupath.lib.gui.commands.Commands;
import qupath.lib.images.ImageData;
import qupath.lib.images.servers.ImageServer;
import qupath.lib.objects.PathObject;
import qupath.lib.objects.PathObjects;
import qupath.lib.regions.RegionRequest;
import qupath.lib.roi.ROIs;
import qupath.lib.roi.interfaces.ROI;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

public class PredictionController extends HBox {
    private static final ResourceBundle resources = ResourceBundle.getBundle("qupath.ext.template.ui.strings");
    private static final Logger logger = LoggerFactory.getLogger(PredictionController.class);
    private int widthAndHeight;
    private File chosenFile;
    private Criteria<Image, DetectedObjects> criteria;
    private Stage stage;
    private long areaOfFullImage;
    private int finalImageSize;
    //private Yolo11Translator yolo11Translator = new Yolo11Translator(0.4F, 0.5F, 640);

    @FXML
    TextField modelLabel;

    @FXML
    ProgressBar progressBar;

    @FXML
    Button makePredictionButton;

    @FXML
    Button modelSelectionButton;

    @FXML
    TextField imageSize;

    @FXML
    Button imageSizeButton;

    @FXML
    Label annotationProcessingLabel;

    @FXML
    Label percentLabel;

    @FXML
    Button viewResults;

    public static PredictionController createInstance() throws IOException {
        return new PredictionController();
    }

    private PredictionController() throws IOException {
        var url = PredictionController.class.getResource("predictionWindow.fxml");
        FXMLLoader loader = new FXMLLoader(url, resources);
        loader.setRoot(this);
        loader.setController(this);
        loader.load();
        progressBar.setVisible(false);
        modelLabel.setText("Selected model: not chosen");
        viewResults.setVisible(false);

        // TODO -> Improve this flow, need it initialized here to activate listeners
        ResultsController.createInstance();
    }


    @FXML
    public void promptForFile(){
        try {
            makePredictionButton.setDisable(true);
            imageSize.setText("");
            imageSize.setDisable(true);
            imageSizeButton.setDisable(true);
            chosenFile = FileChoosers.promptForFile("Model selection");
            modelLabel.setText("Selected model: " + chosenFile.getName());
            imageSize.setDisable(false);
            imageSizeButton.setDisable(false);
        } catch (NullPointerException npe){
            Dialogs.showErrorMessage("File selection errror", "No file selected");
        }
    }

    @FXML
    public void registerImageSize(){
        try {
            finalImageSize = Integer.parseInt(imageSize.getText());
            if(finalImageSize < 32 || finalImageSize > 1600){
                throw new IllegalArgumentException();
            }
            widthAndHeight = finalImageSize;
            defineCriteria(Paths.get(chosenFile.getAbsolutePath()), chosenFile.getName(), finalImageSize);
            makePredictionButton.setDisable(false);
            imageSize.setDisable(true);
        } catch (NumberFormatException nfe){
            Dialogs.showErrorMessage("Invalid input",
                    "Please enter the size of expected input image as '640' or '1024' for example");
        } catch (IllegalArgumentException iae){
            Dialogs.showErrorMessage("Invalid image size",
                    "Image size should be between 32 and 1600");
        }
    }

    public void defineCriteria(Path absolutePath, String fileName, int imageSize) {
        logger.info("GPU Count: {}, has GPU: {}", Engine.getInstance().getGpuCount(), Engine.getInstance().getGpuCount() > 0);
        criteria =  Criteria.builder()
                .optEngine("PyTorch")
                .setTypes(Image.class, DetectedObjects.class)
                .optTranslator(new Yolo11Translator(0.4F, 0.5F, imageSize))
                //.optTranslator(YoloV8Translator.builder().build())
                //.optDevice(Device.gpu())
                .optModelPath(absolutePath)
                .optModelName(fileName)
                .build();
    }

    @FXML
    public void handlePrediction() throws IOException {
        ImageData<?> imageData = QuPathGUI.getInstance().getImageData();

        if(!ErrorHandling.isImagePresent()) {
            return;
        }

        areaOfFullImage = (long) imageData.getServer().getHeight() * imageData.getServer().getWidth();
        logger.info("IMAGE AREA CALCULATION -> Width: {}, Height: {}, Area: {}", imageData.getServer().getWidth(), imageData.getServer().getHeight(), areaOfFullImage);

        ImageServer<?> imageServer = QuPathGUI.getInstance().getImageData().getServer();

        if(!ErrorHandling.isSelectionPresent()){
            return;
        }
        Set<PathObject> selectedAnnotations = QuPathGUI.getInstance().getImageData().getHierarchy().getSelectionModel().getSelectedObjects();
        for(PathObject annotation : selectedAnnotations){
            if(ErrorHandling.isImageLessThanChosenDimensions(annotation, finalImageSize)) return;
        }

        // set all variables to 0 for each new prediction
        PredictionSummary.initializeFields();

        makeElementsVisible();

        TaskRunner taskRunner = new TaskRunner(selectedAnnotations, imageServer, imageData);
        progressBar.progressProperty().bind(taskRunner.progressProperty());
        annotationProcessingLabel.textProperty().bind(taskRunner.messageProperty());
        percentLabel.textProperty().bind(taskRunner.progressProperty().multiply(100).asString("%.0f%%"));

        Thread thread = new Thread(taskRunner);
        thread.setDaemon(true);
        thread.start();


        taskRunner.setOnSucceeded(e -> {
//            ArrayList<Long> timeUsageFromInference = yolo11Translator.getInferenceTimes();
//            double sum = 0;
//            for (Long number : timeUsageFromInference) {
//                sum += number;
//            }
//            double mean = sum / timeUsageFromInference.size();
//            logger.info("Highest inference time: {}, Lowest inference time: {}, Mean inference time: {}",
//                    Collections.max(timeUsageFromInference),
//                    Collections.min(timeUsageFromInference), mean);

            PredictionResult result = taskRunner.getValue();

            PredictionSummary.setTimeUsageRawValue(result.time());
            PredictionSummary.setTotalAnnotations(result.totalAnnotation());
            PredictionSummary.setRedAnnotations(result.red());
            PredictionSummary.setOrangeAnnotations(result.orange());
            PredictionSummary.setYellowAnnotations(result.yellow());
            PredictionSummary.setGreenAnnotations(result.green());
            PredictionSummary.setAreaCoveredByCurrentRun(result.areaOfCurrentSelection());
            PredictionSummary.setTotalAreaCovered(result.totalAreaCovered());
        });
    }

    private void makeElementsVisible() {
        progressBar.setVisible(true);
    }


    class TaskRunner extends Task<PredictionResult>{
        private final Set<PathObject> selectedAnnotations;
        private final ImageServer<?> imageServer;
        private final ImageData<?> imageData;
        private int redCounter = 0;
        private int orangeCounter = 0;
        private int yellowCounter = 0;
        private int greenCounter = 0;
        private int totalAnnotations = 0;
        private double areaCoveredByCurrentRun = 0;
        private double totalAreaCovered = 0;

        TaskRunner(Set<PathObject> selectedAnnotations, ImageServer<?> imageServer,
                   ImageData<?> imageData){
            this.selectedAnnotations = selectedAnnotations;
            this.imageServer = imageServer;
            this.imageData = imageData;
        }

        @Override
        protected PredictionResult call() throws Exception {
            long startTime = System.nanoTime();
            buttonsDisabled(true);
            try (ZooModel<Image, DetectedObjects> model = criteria.loadModel();
                 Predictor<Image, DetectedObjects> predictor = model.newPredictor()) {
                logger.info("Model device: {}", model.getNDManager().getDevice());

                // Iterate through all selected annotations
                int annotationCounter = 1;
                for (PathObject annotation : selectedAnnotations) {
                    calculateAreaOfSelectedAnnotation(annotation);

                    // Informing user of status
                    updateMessage("Processing annotation: " + annotationCounter + "/" + selectedAnnotations.size());
                    annotationCounter++;

                    // Lock the annotation so the user does not move it when scrolling through results
                    annotation.setLocked(true);

                    // Calculate how many rows and columns based on size of selected annotation
                    int numberOfColumns = (int) Math.floor(annotation.getROI().getBoundsWidth() / widthAndHeight);
                    int numberOfRows = (int) Math.floor(annotation.getROI().getBoundsHeight() / widthAndHeight);

                    //
                    int totalNumberOfIterations = numberOfColumns * numberOfRows;

//                    logger.info("Number of columns: {}, number of rows: {}", numberOfColumns, numberOfRows);
//                    logger.info("Top left corner of annotation: ({},{})", annotation.getROI().getBoundsX(), annotation.getROI().getBoundsY());
//                    logger.info("Width and height of annotations: ({},{})", annotation.getROI().getBoundsWidth(), annotation.getROI().getBoundsHeight());
//                    logger.info("End of annotation (x, y): ({},{})", annotation.getROI().getBoundsX() + annotation.getROI().getBoundsWidth(),
//                            annotation.getROI().getBoundsY() + annotation.getROI().getBoundsHeight());

                    long counter = 1;

                    // Iterate through each cell
                    for (int i = 0; i < numberOfRows; i++) {
                        for (int j = 0; j < numberOfColumns; j++) {
                            ROI currentPatch = calculateROIPatch(annotation, i, j);

                            Image image = fetchImageRegionFromPatch(imageServer, currentPatch);

                            DetectedObjects detection = predictor.predict(image);
                            logger.info("Detections: {}", detection);

                            createAnnotation(currentPatch, annotation, detection);

                            Commands.refreshObjectIDs(imageData, false);

                            updateProgress(counter, totalNumberOfIterations);
                            counter++;
                        }
                    }
                }
            }
            catch (TranslateException | IOException | ModelNotFoundException | MalformedModelException e) {
                Dialogs.showErrorMessage(resources.getString("error.prediction"), resources.getString("error.prediction.description"));
                logger.error(e.getMessage());
            }
            calculateTotalAreaCovered();
            buttonsDisabled(false);
            viewResults.setVisible(true);
            long endTime = System.nanoTime();
            return new PredictionResult(endTime - startTime, redCounter, orangeCounter, yellowCounter, greenCounter, areaCoveredByCurrentRun, totalAreaCovered, totalAnnotations);
        }

        private void calculateAreaOfSelectedAnnotation(PathObject annotation) {
            double area = (((annotation.getROI().getBoundsHeight() * annotation.getROI().getBoundsWidth())/areaOfFullImage) * 100);
            areaCoveredByCurrentRun += area;
        }

        private void calculateTotalAreaCovered(){
            double tempArea = 0;
            ArrayList<PathObject> allAnnotations =
                    (ArrayList<PathObject>) QuPathGUI.getInstance().getImageData().getHierarchy().getAnnotationObjects();

            for(PathObject obj : allAnnotations){
                if(obj.hasChildObjects()){
                    double areaCalculated = obj.getROI().getBoundsHeight() * obj.getROI().getBoundsWidth();
                    tempArea += areaCalculated;
                    //logger.info("Area calculated for object: {}", tempArea);
                    //logger.info("Object: {}", obj);
                    //logger.info("Width, height: {}, {}", obj.getROI().getBoundsWidth(), obj.getROI().getBoundsHeight());
                }
            }
            //logger.info("Total area after iterating: {}", tempArea);
            totalAreaCovered = ((tempArea/areaOfFullImage) * 100);
            //logger.info("Total area after dividing: {}", totalAreaCovered);
            //logger.info("Total area of full image: {}", areaOfFullImage);
        }

        void buttonsDisabled(boolean bool){
            modelSelectionButton.setDisable(bool);
            makePredictionButton.setDisable(bool);
            imageSizeButton.setDisable(bool);
            viewResults.setDisable(bool);
        }
        private ROI calculateROIPatch(PathObject annotation, int i, int j){
            double newTopLeftX = annotation.getROI().getBoundsX() + (widthAndHeight * j);
            double newTopLeftY = annotation.getROI().getBoundsY() + (widthAndHeight * i);
            logger.info("New top left corner: ({}, {})", newTopLeftX, newTopLeftY);
            return ROIs.createRectangleROI(newTopLeftX, newTopLeftY, widthAndHeight, widthAndHeight);
        }

        private Image fetchImageRegionFromPatch(ImageServer<?> imageServer, ROI currentPatch) throws IOException {
            RegionRequest fetchRegionRequest = RegionRequest.createInstance(imageServer.getPath(), 1, currentPatch);

            BufferedImage patch = (BufferedImage) imageServer.readRegion(fetchRegionRequest);

            Image extractedImage = ImageFactory.getInstance().fromImage(patch);

            patch.flush();

            return extractedImage;
        }


        private void createAnnotation(ROI roi, PathObject annotation, DetectedObjects detections){
            for (int i = 0; i < Objects.requireNonNull(detections).getNumberOfObjects(); i++) {
                // iterate through, and fetch, detections
                DetectedObjects.DetectedObject detection = detections.item(i);

                // create pathObject
                PathObject pathObject = createPathObject(detection, roi);

                // style pathObject
                stylePathObject(pathObject, detection);

                //logger.info("Chosen color: {}", pathObject.getColor());
                // save annotation
                annotation.addChildObject(pathObject);
                //predictionResult.setText("Detection added: " + pathObject + ", Probability: " + detection.getProbability());
            }
        }

        private PathObject createPathObject(DetectedObjects.DetectedObject detection, ROI roi){
            BoundingBox box = detection.getBoundingBox();
            double x = (box.getBounds().getX() * widthAndHeight) + roi.getBoundsX();
            double y = (box.getBounds().getY() * widthAndHeight) + roi.getBoundsY();
            double width = box.getBounds().getWidth() * widthAndHeight;
            double height = box.getBounds().getHeight() * widthAndHeight;
            return PathObjects.createAnnotationObject(ROIs.createRectangleROI(x, y, width, height));
        }

        private void stylePathObject(PathObject pathObject, DetectedObjects.DetectedObject detection){
            pathObject.setClassification(detection.getClassName());
            double probability = detection.getProbability();

            pathObject.getMeasurements().put("Probability", probability);
            pathObject.getMetadata().put("Probability", Double.toString(probability));
            pathObject.getMetadata().put("Model", chosenFile.getName());
            if(probability <= 0.60){
                pathObject.setColor(255, 0, 0); // -65536
                redCounter += 1;
                totalAnnotations += 1;
                //PredictionSummary.incrementRedAnnotations();
            }
            else if((probability > 0.60) && (probability <= 0.80)){
                pathObject.setColor(255, 128, 0); // -32768
                orangeCounter += 1;
                totalAnnotations += 1;
                //PredictionSummary.incrementOrangeAnnotations();
            }
            else if((probability > 0.80) && (probability <= 0.90)){
                pathObject.setColor(255, 255, 0); // -256
                yellowCounter += 1;
                totalAnnotations += 1;
                //PredictionSummary.incrementYellowAnnotations();
            }
            else {
                pathObject.setColor(0, 255, 0);
                greenCounter += 1;
                totalAnnotations += 1;
                //PredictionSummary.incrementGreenAnnotations();
            }
        }
    }

    @FXML
    public void openResultsScene(){
        if (stage == null) {
            try {
                stage = new Stage();
                Scene scene = new Scene(ResultsController.createInstance());
                stage.initOwner(QuPathGUI.getInstance().getStage());
                stage.setTitle(resources.getString("stage.title"));
                stage.setScene(scene);
                stage.setResizable(false);
            } catch (IOException e) {
                Dialogs.showErrorMessage(resources.getString("error"), resources.getString("error.gui-loading-failed"));
                logger.error("Unable to load extension interface FXML", e);
            }
        }
        stage.show();
    }
}
