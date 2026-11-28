# ai-service/app/image_classifier.py
"""Optional MobileNetV2 equipment image damage classifier (NORMAL vs DAMAGED)."""

import io
import logging
import os
from pathlib import Path
from typing import Optional

import numpy as np
from PIL import Image

from app.schemas import ClassifyImageResponse

logger = logging.getLogger(__name__)

BASE_DIR = Path(__file__).resolve().parent.parent
DEFAULT_IMAGE_MODEL_PATH = BASE_DIR / "models" / "image_classifier.keras"
IMG_SIZE = (224, 224)


class ImageDamageClassifier:
    """
    Lazily loads a trained MobileNetV2 Keras model when available and enabled.
    When TensorFlow or the trained model file is absent, stays disabled without affecting tabular AI.
    """

    def __init__(self, model_path: Path = DEFAULT_IMAGE_MODEL_PATH) -> None:
        self.model_path = model_path
        self.model = None
        self.enabled = os.getenv("ENABLE_IMAGE_AI", "false").lower() == "true"

    def try_load(self) -> None:
        if not self.enabled:
            logger.info("Image damage classifier disabled (set ENABLE_IMAGE_AI=true to enable).")
            return
        if not self.model_path.exists():
            logger.warning("Image model file not found at %s. Run train_image.py first.", self.model_path)
            return
        try:
            from tensorflow import keras

            self.model = keras.models.load_model(self.model_path)
            logger.info("Loaded MobileNetV2 image classifier from %s", self.model_path)
        except Exception as exc:
            logger.warning("Could not load MobileNetV2 image classifier: %s", exc)
            self.model = None

    @property
    def is_loaded(self) -> bool:
        return self.model is not None

    def classify(self, image_bytes: bytes) -> Optional[ClassifyImageResponse]:
        if self.model is None:
            return None

        with Image.open(io.BytesIO(image_bytes)) as img:
            rgb = img.convert("RGB").resize(IMG_SIZE)
            arr = np.asarray(rgb, dtype=np.float32)

        batch = np.expand_dims(arr, axis=0)
        # Sigmoid output from train_image.py represents P(NORMAL) (class 1 in ['DAMAGED', 'NORMAL'])
        prob_normal = float(self.model.predict(batch, verbose=0)[0][0])
        prob_normal = max(0.0, min(1.0, prob_normal))

        if prob_normal >= 0.5:
            return ClassifyImageResponse(label="NORMAL", confidence=round(prob_normal, 4))
        return ClassifyImageResponse(label="DAMAGED", confidence=round(1.0 - prob_normal, 4))
