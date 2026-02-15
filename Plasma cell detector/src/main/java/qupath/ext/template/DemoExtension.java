package qupath.ext.template;

import ai.djl.Device;
import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qupath.ext.template.errorHandling.ErrorHandling;
import qupath.ext.template.ui.ActiveLearningController;
import qupath.ext.template.ui.PredictionController;
import qupath.fx.dialogs.Dialogs;
import qupath.lib.common.Version;
import qupath.lib.gui.QuPathGUI;
import qupath.lib.gui.extensions.QuPathExtension;

import java.awt.event.KeyEvent;
import java.io.IOException;
import java.util.ResourceBundle;


/**
 * This is a demo to provide a template for creating a new QuPath extension.
 * <p>
 * It doesn't do much - it just shows how to add a menu item and a preference.
 * See the code and comments below for more info.
 * <p>
 * <b>Important!</b> For your extension to work in QuPath, you need to make sure the name &amp; package
 * of this class is consistent with the file
 * <pre>
 *     /resources/META-INF/services/qupath.lib.gui.extensions.QuPathExtension
 * </pre>
 */
public class DemoExtension implements QuPathExtension {
	/**
	 * A resource bundle containing all the text used by the extension. This may be useful for translation to other languages.
	 * Note that this is optional, and you can define the text within the code and FXML files that you use.
	 */
	private static final ResourceBundle resources = ResourceBundle.getBundle("qupath.ext.template.ui.strings");

	/**
	 * Logger for DemoExtension class, this is used to display both information and error in QuPath's log
	 */
	private static final Logger logger = LoggerFactory.getLogger(DemoExtension.class);

	/**
	 * Name for extension
	 */
	private static final String EXTENSION_NAME = resources.getString("name");

	/**
	 * Short description, used under 'Extensions > Installed extensions'
	 */
	private static final String EXTENSION_DESCRIPTION = resources.getString("description");

	/**
	 * QuPath version that the extension is designed to work with.
	 * This allows QuPath to inform the user if it seems to be incompatible.
	 */
	private static final Version EXTENSION_QUPATH_VERSION = Version.parse("v0.6.0");

	/**
	 * Flag whether the extension is already installed (might not be needed... but we'll do it anyway)
	 */
	private boolean isInstalled = false;

	/**
	 * Create a stage for the prediction window
	 */
	private Stage predictionStage;

	/**
	 * Create a stage for the active learning window
	 */
    private Stage activeLearningStage;

    /**
     * Reference to controller for active learning window, needed to call refresh functions etc
     */
    private ActiveLearningController activeLearningController;

	@Override
	public void installExtension(QuPathGUI qupath) {
		if (isInstalled) {
			logger.debug("{} is already installed", getName());
			return;
		}
		isInstalled = true;
		addMenuItem(qupath);
	}


	/**
	 * Demo showing how a new command can be added to a QuPath menu.
	 * @param qupath The QuPath GUI
	 */
	private void addMenuItem(QuPathGUI qupath) {
		var menu = qupath.getMenu("Extensions>" + EXTENSION_NAME, true);
        MenuItem activeLearningItem = new MenuItem("Active learning");
		MenuItem predictionItem = new MenuItem("Prediction");
		predictionItem.setOnAction(e -> createPredictionStage());
        activeLearningItem.setOnAction(e -> createActiveLearningStage());
		menu.getItems().addAll(predictionItem, activeLearningItem);
	}

	/**
	 * Creating a new stage with a JavaFX FXML interface.
	 */
	private void createPredictionStage() {
		if (predictionStage == null) {
			try {
				predictionStage = new Stage();
				Scene scene = new Scene(PredictionController.createInstance());
				predictionStage.initOwner(QuPathGUI.getInstance().getStage());
				predictionStage.setTitle(resources.getString("stage.title"));
				predictionStage.setScene(scene);
				predictionStage.setResizable(false);
			} catch (IOException e) {
				Dialogs.showErrorMessage(resources.getString("error"), resources.getString("error.gui-loading-failed"));
				logger.error("Unable to load extension interface FXML", e);
			}
		}
		predictionStage.show();
//        Device device = Device.of("GPU", 1);
//        logger.info("GPU Device: {}", device.toString());
	}

	/**
	 * Creating a new stage with a JavaFX FXML interface.
	 */
    private void createActiveLearningStage() {
        if(!ErrorHandling.isPredictionsPresent()){
            return;
        }

        if (activeLearningStage == null) {
            try {
                activeLearningStage = new Stage();
                activeLearningController = ActiveLearningController.createInstance();
                Scene scene = new Scene(activeLearningController);
                scene.setOnKeyPressed(event -> {
                    if(event.getCode() == KeyCode.A){
                        activeLearningController.fetchPrevious();
                    }
                    if(event.getCode() == KeyCode.D){
                        activeLearningController.fetchNextPredictions();
                    }
                });
                activeLearningStage.initOwner(QuPathGUI.getInstance().getStage());
                activeLearningStage.setTitle(resources.getString("stage.title"));
                activeLearningStage.setScene(scene);
                activeLearningStage.setResizable(false);
            } catch (IOException e) {
                Dialogs.showErrorMessage(resources.getString("error"), resources.getString("error.gui-loading-failed"));
                logger.error("Unable to load extension interface FXML", e);
            }
        }

        activeLearningController.setup();
        activeLearningStage.show();
    }

    @Override
	public String getName() {
		return EXTENSION_NAME;
	}

	@Override
	public String getDescription() {
		return EXTENSION_DESCRIPTION;
	}
	
	@Override
	public Version getQuPathVersion() {
		return EXTENSION_QUPATH_VERSION;
	}
}