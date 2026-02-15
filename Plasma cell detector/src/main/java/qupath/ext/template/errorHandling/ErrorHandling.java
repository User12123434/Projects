package qupath.ext.template.errorHandling;

import qupath.fx.dialogs.Dialogs;
import qupath.lib.gui.QuPathGUI;
import qupath.lib.objects.PathObject;

import java.util.ResourceBundle;

public class ErrorHandling {
    /**
     * Logger for ErrorHandling class, this is used to display both information and error in QuPath's log
     */
    private static final ResourceBundle resources = ResourceBundle.getBundle("qupath.ext.template.ui.strings");

    private ErrorHandling(){}

    public static boolean isImagePresent(){
        if(QuPathGUI.getInstance().getImageData() == null){
            Dialogs.showErrorMessage(resources.getString("error.image"), resources.getString("error.image.description"));
            return false;
        }
        return true;
    }

    public static boolean isSelectionPresent(){
        if(QuPathGUI.getInstance().getImageData().getHierarchy().getSelectionModel().getSelectedObjects().isEmpty()){
            Dialogs.showErrorMessage(resources.getString("error.annotations"), resources.getString("error.annotations.description"));
            return false;
        }
        return true;
    }

    public static boolean isPredictionsPresent(){
        if(!isImagePresent()) return false;

        for(PathObject pathObject : QuPathGUI.getInstance().getImageData().getHierarchy().getAnnotationObjects()){
            double prob = pathObject.getMeasurementList().get("Probability");
            if(!(Double.isNaN(prob))){
                return true;
            }
        }
        Dialogs.showErrorMessage("Active learning workflow", "There are no predictions in current project");
        return false;
    }

    public static boolean isImageLessThanChosenDimensions(PathObject annotation, int imageSize){
        if((annotation.getROI().getBoundsHeight() < imageSize) || (annotation.getROI().getBoundsWidth() < imageSize)){
            Dialogs.showErrorMessage("Error with annotation size", "Height or width is less than " + imageSize);
            return true;
        }
        return false;
    }
}
