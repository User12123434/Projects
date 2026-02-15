# QuPath Extension
The original example template can be found at [QuPath Extension Template](https://github.com/qupath/qupath-extension-template). 

## Before using the extension
### 1. Export your YOLO-model to torchscript
For GPU-enabled model:
```
from ultralytics import YOLO
import torch

# image size used for training
imgsz = 640
# load model weights from the best epoch
model = YOLO("best.pt")

gpu_path = model.export(format="torchscript", imgsz=imgsz, device=0)
```

For CPU-enabled model:
```
from ultralytics import YOLO
import torch

# image size used for training
imgsz = 640
# load model weights from the best epoch
model = YOLO("best.pt")

gpu_path = model.export(format="torchscript", imgsz=imgsz)
```

### 2. Make sure you have PyTorch installed
This is best achieved by using the extension "Deep Java Library" in QuPath seen in the image below, click on "Manage DJL Engines". 
<img width="274" height="177" alt="image" src="https://github.com/user-attachments/assets/8c1d6555-ce0a-49ce-9a32-29e7939526fe" />

Afterwards, find the section for "PyTorch" (which is labeled default) and press the button "Check / Download". Everything is good to once you see the green circle and button text "Available".  

<img width="414" height="477" alt="image" src="https://github.com/user-attachments/assets/0412d14e-9970-4d4e-984c-3478088295e6" />


## Using the extension
Please find the .jar file within the [build folder](https://github.com/KristianJon/MasterThesis/tree/main/QuPath%20Extension/qupath-extension-template/build/libs). The user simply needs to drag this file onto their QuPath-program and restart. Afterwards, the extension should be available through "Extensions -> Plasma Cell Detector". 

<img width="242" height="174" alt="image" src="https://github.com/user-attachments/assets/3cb24f9a-465e-4cdc-a1bc-9e818dd4f1e1" />

The user will get an error if: 
- No image is opened
- No annotation is selected

The user should:
- Open an image
- Use the rectangle tool to create an annotation
- Select the annotation
- Press the "predict" button seen below

<img width="609" height="437" alt="image" src="https://github.com/user-attachments/assets/8a65f3e6-fe01-4dc6-a53b-e6ea317f7167" />

## Results
From the annotation seen below, 316 annotations were created. The sample image can be obtained from the public [zenodo dataset](https://zenodo.org/records/14933088)
<img width="925" height="594" alt="image" src="https://github.com/user-attachments/assets/6ce22bf2-cf1e-4e08-b721-4daa48344158" />

1. All of the new annotations are created as child annotations of the main rectangle created earlier.  
2. All annotations have the name "YoloDetection", so they can be filtered from the annotation section.  
3. The probability of each annotation is added in the measurement list.  
4. All annotations can be deleted simply by deleting the main parent element (rectangle created earlier). 

At the top right corner, when zoomed in, some of the annotations are:  
<img width="1192" height="850" alt="image" src="https://github.com/user-attachments/assets/912ce12e-51d4-4986-a069-e940878c2c3f" />

