package qupath.ext.template.ui;

import javafx.animation.PauseTransition;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qupath.fx.dialogs.Dialogs;
import qupath.lib.gui.QuPathGUI;
import qupath.lib.gui.commands.Commands;
import qupath.lib.images.servers.ImageServer;
import qupath.lib.objects.PathObject;
import qupath.lib.regions.RegionRequest;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.*;

// TODO -> Window for reviewing processed selections (in case M changes opinion) with the option to change them
// TODO -> Maybe when a cell is clicked, you will see a dropdown with the current selection - the user will be able to change ti

// TODO -> BUG -> If review is clicked twice, the original selection is altered AND both buttons are disabled
// REWORK CLASS:
// KEEP FETCH PREDICTIONS AS IS, WHEN "REVIEW" IS SELECTED WE CAN JUST REMOVE ALL ELEMENTS THAT DO NOT HAVE CLASSIFICATION AS VERIFIED

public class ActiveLearningController extends BorderPane {
    private static final Logger logger = LoggerFactory.getLogger(ActiveLearningController.class);
    private static final ResourceBundle resources = ResourceBundle.getBundle("qupath.ext.template.ui.strings");
    private List<PathObject> predictionsMadeByModel = new ArrayList<>();
    private final ArrayList<PathObject> selectedAnnotations = new ArrayList<>();
    private final ArrayList<PathObject> allAnnotationsInGrid = new ArrayList<>();
    private int currentGridIndex = 0;
    private boolean reviewMode = false;

    @FXML
    GridPane gridNode;

    @FXML
    Button previous;

    @FXML
    Button next;

    @FXML
    Button verifyAnnotations;

    @FXML
    CheckBox reviewSelection;

    @FXML
    Label totalPageCount;

    @FXML
    Label currentPageID;

    public static ActiveLearningController createInstance() throws IOException {
        return new ActiveLearningController();
    }

    private ActiveLearningController() throws IOException {
        var url = ResultsController.class.getResource("activeLearningWindow.fxml");
        FXMLLoader loader = new FXMLLoader(url, resources);
        loader.setRoot(this);
        loader.setController(this);
        loader.load();
    }

    public void setup(){
        currentGridIndex = 0;
        currentPageID.setText("1");
        deleteGrid();
        fetchPredictions();
        sortPredictions();
        handleButtons();
        calculatePageInformation();
        addPredictionsToGrid(currentGridIndex);
    }

    private void calculatePageInformation() {
        int getCurrentPage = Integer.parseInt(currentPageID.textProperty().get());
        currentPageID.setText(String.valueOf(getCurrentPage));
        int numberOfPages = (int) Math.ceil((double) predictionsMadeByModel.size() / 25);
        if(numberOfPages == 0){
            numberOfPages = 1;
        }
        totalPageCount.setText(String.valueOf(numberOfPages));
    }

    private void handleButtons() {
        if((currentGridIndex == 0)){
            previous.setDisable(true);
        }
        if((Integer.parseInt(currentPageID.textProperty().get()) > 1)){
            previous.setDisable(false);
        }
        next.setDisable((predictionsMadeByModel.size() < 25) || ((currentGridIndex + 26) > predictionsMadeByModel.size()));
        logger.info("Current grid index: {}", currentGridIndex);
        logger.info("Size of prediction list: {}", predictionsMadeByModel.size());
        logger.info("Predictions made by model < 25? {}, (currentGridIndex + 25) > predictions made by model? {}",
                (predictionsMadeByModel.size() < 25), ((currentGridIndex + 25) > predictionsMadeByModel.size()));
    }

    // TODO -> Find prediction with lowest confidence and find nearest 24 neighbors
    // TODO -> This is what should be used to populate the list of predictions
    // TODO -> When the next button is clicked, the next lowest confidence that's not already part of the
    // TODO -> current selection needs to be found
    private void fetchPredictions(){
        predictionsMadeByModel.clear();
        for(PathObject pathObject : QuPathGUI.getInstance().getImageData().getHierarchy().getAnnotationObjects()){
            double prob = pathObject.getMeasurementList().get("Probability");
            if(!(Double.isNaN(prob))){
                String verified = pathObject.getClassification();
                if(Objects.equals(verified, "plasma cell")){
                    predictionsMadeByModel.add(pathObject);
                }
            }
        }
    }

    private void sortPredictions(){
        predictionsMadeByModel.sort(Comparator.comparingDouble(a -> Double.parseDouble(a.getMetadata().get("Probability"))));
    }

    // TODO
    // Find prediction with lowest confidence
    // Find 24 nearest neighbor predictions
    // Populate grid
    // Have a button: "verify predictions"
    // When clicked, every cell within marked pane have to get metadata: verified as: TP
    // Every other cell (non-marked) must get metadata: verified as: FP
    // Then re-fetch the list of predictions and filter out any prediction that has "verified as:" metadata
    private void addPredictionsToGrid(int currentGridIndex){
        // Clear grid every time
        // Maybe just an if-check inside loop to see if the size of predictions
        // left is less than iteration?
        try {
            gridNode.getChildren().clear();
            allAnnotationsInGrid.clear();
            int row = 0;
            int column = 0;
            //ArrayList<PathObject> currentSelection = new ArrayList<>();
            //int incrementCounter = 0;
            ImageServer<?> imageServer = QuPathGUI.getInstance().getImageData().getServer();

            //logger.info("Received index: {}", currentGridIndex);
            // Need not for each, but for range

            for (int i = currentGridIndex; i < currentGridIndex + 25; i++) {
                if (i >= predictionsMadeByModel.size()) {
                    break;
                }
                StackPane pane = new StackPane();
                pane.setPrefWidth(100);
                pane.setPrefHeight(100);
                pane.setAlignment(Pos.CENTER);
                Label label = new Label();

                PathObject currentObject = predictionsMadeByModel.get(i);
                allAnnotationsInGrid.add(currentObject);

                RegionRequest fetchRegionRequest = RegionRequest.createInstance(imageServer.getPath(), 1, currentObject.getROI());
                BufferedImage patch = (BufferedImage) imageServer.readRegion(fetchRegionRequest);

                Image fxImage = SwingFXUtils.toFXImage(patch, null);

                patch.flush();
                ImageView image = new ImageView(fxImage);

                // FOR LATER WHEN WE IMPLEMENT SINGLE VIEW
//                if(i == 10){
//                    image.setFitHeight(200);
//                    image.setFitWidth(200);
//                    image.setPreserveRatio(true);
//                    image.setSmooth(true);
//                }

                pane.getChildren().add(image);

                if(Objects.equals(currentObject.getClassification(), "Verified plasma cell")){
                    label.setText("PL");
                    label.setTextFill(Color.BLUE);
                    label.setFont(Font.font(label.getFont().getFamily(), FontWeight.BOLD, label.getFont().getSize()));
                    pane.getChildren().add(label);
                }
                if(Objects.equals(currentObject.getClassification(), "Not plasma cell")){
                    label.setText("Not PL");
                    label.setTextFill(Color.RED);
                    label.setFont(Font.font(label.getFont().getFamily(), FontWeight.BOLD, label.getFont().getSize()));
                    pane.getChildren().add(label);
                }

                handlePaneClicks(pane, currentObject);

                gridNode.add(pane, column, row);

                column++;

                if (column % 5 == 0) {
                    //logger.info("i value is {}", i);
                    column = 0;
                    row += 1;
                }
                //logger.info("column is {}, row is {}", column, row);
            }
        } catch (IOException e) {
            Dialogs.showErrorMessage("Error reading region", "Could not read requested region");
        }
//        logger.info("Grid node size: {}", gridNode.getChildren().size());
    }

    private void handlePaneClicks(StackPane pane, PathObject o) {
        PauseTransition singleClickDelay = new PauseTransition(Duration.millis(150));

        singleClickDelay.setOnFinished(event -> {
            if(selectedAnnotations.contains(o)){
                pane.setStyle("");
                selectedAnnotations.remove(o);
            } else{
                pane.setStyle("-fx-border-color: #87CEEB; -fx-border-width: 4px;");
                selectedAnnotations.add(o);
            }
        });


        pane.setOnMouseClicked(e -> {

            if(e.getButton() != MouseButton.PRIMARY) return;

            if(e.getClickCount() == 1){
                singleClickDelay.playFromStart();
            } else if(e.getClickCount() == 2){
                singleClickDelay.stop();
                QuPathGUI.getInstance().getViewer().centerROI(o.getROI());
                QuPathGUI.getInstance().getImageData().getHierarchy().getSelectionModel().setSelectedObject(o);
                e.consume();
            }
        });
    }

    private void clearSelectedAnnotations(){
        selectedAnnotations.clear();
    }

//    @FXML
//    public void onCellClicked(MouseEvent event){
//
//    }

    @FXML
    public void fetchNextPredictions(){
        if(next.isDisable()) return; // in case "d"-key is used
        // Only continue if size of predictions made are greater than 25, otherwise next-button must be disabled
        currentGridIndex += 25;
        addPredictionsToGrid(currentGridIndex);
        int currentPage = Integer.parseInt(currentPageID.textProperty().get());
        currentPageID.setText(String.valueOf(currentPage + 1));
        handleButtons();
//
//
//
//
//
//
//
//
//
//        if(next.isDisable()) return; // in case "d"-key is used
//        // Check if we have more than +25 predictions, if we don't: s
//        // Clear selected annotations
//        clearSelectedAnnotations();
//        logger.info("Selected annotations: {}", selectedAnnotations);
//
//        if((currentGridIndex + 25) > predictionsMadeByModel.size()){
//            next.setDisable(true);
//        }
//
//        if(previous.isDisable()){
//            previous.setDisable(false);
//        }
//        currentGridIndex += 25;
//        addPredictionsToGrid(currentGridIndex);
//        int currentPage = Integer.parseInt(currentPageID.textProperty().get());
//        currentPageID.setText(String.valueOf(currentPage + 1));
//
//        logger.info("GridIndex for next: {}", currentGridIndex);
    }

    @FXML
    public void fetchPrevious(){
        if(currentGridIndex == 0) return;
        next.setDisable(false);
        clearSelectedAnnotations();
        currentGridIndex -= 25;
        addPredictionsToGrid(currentGridIndex);
        int currentPage = Integer.parseInt(currentPageID.textProperty().get());
        currentPageID.setText(String.valueOf(currentPage - 1));

        if(currentGridIndex < 25){
            previous.setDisable(true);
            next.setDisable(false);
        }
        logger.info("GridIndex for previous: {}", currentGridIndex);
    }

    @FXML
    public void deleteGrid(){
        gridNode.getChildren().clear();
    }

    @FXML
    public void verifySelectedAnnotations() throws IOException {
        if(reviewMode){
            for(PathObject pathObject : selectedAnnotations){
                if(Objects.equals(pathObject.getClassification(), "Verified plasma cell")){
                    pathObject.setClassification("Not plasma cell");
                } else {
                    pathObject.setClassification("Verified plasma cell");
                }
            }
            deleteGrid();
            addPredictionsToGrid(currentGridIndex);
            return;
        }
        for(PathObject pathObject : selectedAnnotations){
            allAnnotationsInGrid.remove(pathObject);
            pathObject.setClassification("Verified plasma cell");
        }

        for(PathObject pathObject : allAnnotationsInGrid){
            pathObject.setClassification("Not plasma cell");
        }
        setup();
        Commands.refreshObjectIDs(QuPathGUI.getInstance().getImageData(), false);
    }

    @FXML
    public void changeViewToReview() throws IOException {
        currentGridIndex = 0;
        currentPageID.setText("1");
        fetchPredictions();
        verifyAnnotations.setText("Verify");
        reviewMode = false;
//        setup();
        if(reviewSelection.isSelected()){
            ArrayList<PathObject> temp = new ArrayList<>();

            for(PathObject obj : QuPathGUI.getInstance().getImageData().getHierarchy().getAnnotationObjects()){
                String verified = obj.getClassification();
                if(Objects.equals(verified, "Verified plasma cell") ||
                        Objects.equals(verified, "Not plasma cell")) {
                    temp.add(obj);
                }
            }
            if(temp.isEmpty()){
                totalPageCount.setText("1");
            }
            if(!temp.isEmpty()){
                totalPageCount.setText(String.valueOf(temp.size()/25));
            }
            predictionsMadeByModel = temp;
            verifyAnnotations.setText("Flip");
            reviewMode = true;
        }
        calculatePageInformation();
        addPredictionsToGrid(currentGridIndex);
        handleButtons();
    }
}