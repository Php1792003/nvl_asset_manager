# ai-service/train_image.py
"""
Optional MobileNetV2 transfer-learning training script for equipment photo damage classification
(2 classes: NORMAL vs DAMAGED).

Dataset directory structure required before running:
  data/images/
  ├── train/
  │   ├── NORMAL/   (photos of intact school equipment: projectors, laptops, speakers...)
  │   └── DAMAGED/  (photos of cracked screens, broken casings, burnt ports, torn cables...)
  └── val/
      ├── NORMAL/
      └── DAMAGED/

Recommended data collection & labeling guide:
  1. Collect at least 150-300 photos per class across real classroom lighting conditions.
  2. Include multiple angles and equipment types; avoid duplicate burst photos across train/val.
  3. Install TensorFlow CPU:  pip install tensorflow-cpu==2.17.0
  4. Run training:            python train_image.py --data-dir data/images --epochs 12
  5. Enable in backend:       AI_IMAGE_ENABLED=true and ENABLE_IMAGE_AI=true in ai-service.
"""

import argparse
import json
from datetime import datetime, timezone
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent
MODELS_DIR = BASE_DIR / "models"
IMAGE_MODEL_PATH = MODELS_DIR / "image_classifier.keras"
IMAGE_META_PATH = MODELS_DIR / "image_model_metadata.json"

IMG_SIZE = (224, 224)
CLASS_NAMES = ["DAMAGED", "NORMAL"]  # Alphabetical order used by Keras image_dataset_from_directory


def train_mobilenet(data_dir: Path, epochs: int, batch_size: int) -> None:
    try:
        import tensorflow as tf
        from tensorflow import keras
        from tensorflow.keras import layers
    except ImportError as exc:
        raise SystemExit(
            "TensorFlow chưa được cài đặt. Chạy 'pip install tensorflow-cpu==2.17.0' trước khi huấn luyện ảnh."
        ) from exc

    train_dir = data_dir / "train"
    val_dir = data_dir / "val"
    if not train_dir.is_dir() or not val_dir.is_dir():
        raise SystemExit(
            f"Không tìm thấy thư mục '{train_dir}' và '{val_dir}'. "
            "Hãy tạo thư mục NORMAL/ và DAMAGED/ bên trong train/ và val/."
        )

    train_ds = keras.utils.image_dataset_from_directory(
        train_dir,
        labels="inferred",
        label_mode="binary",
        class_names=CLASS_NAMES,
        image_size=IMG_SIZE,
        batch_size=batch_size,
        shuffle=True,
        seed=42,
    )
    val_ds = keras.utils.image_dataset_from_directory(
        val_dir,
        labels="inferred",
        label_mode="binary",
        class_names=CLASS_NAMES,
        image_size=IMG_SIZE,
        batch_size=batch_size,
        shuffle=False,
    )

    autotune = tf.data.AUTOTUNE
    train_ds = train_ds.prefetch(buffer_size=autotune)
    val_ds = val_ds.prefetch(buffer_size=autotune)

    data_augmentation = keras.Sequential(
        [
            layers.RandomFlip("horizontal"),
            layers.RandomRotation(0.12),
            layers.RandomZoom(0.12),
            layers.RandomContrast(0.15),
        ],
        name="augmentation",
    )

    base_model = keras.applications.MobileNetV2(
        input_shape=(IMG_SIZE[0], IMG_SIZE[1], 3),
        include_top=False,
        weights="imagenet",
    )
    base_model.trainable = False

    inputs = keras.Input(shape=(IMG_SIZE[0], IMG_SIZE[1], 3))
    x = data_augmentation(inputs)
    x = keras.applications.mobilenet_v2.preprocess_input(x)
    x = base_model(x, training=False)
    x = layers.GlobalAveragePooling2D()(x)
    x = layers.Dropout(0.3)(x)
    outputs = layers.Dense(1, activation="sigmoid")(x)  # Output = P(NORMAL), 1 - Output = P(DAMAGED)

    model = keras.Model(inputs, outputs)
    model.compile(
        optimizer=keras.optimizers.Adam(learning_rate=1e-3),
        loss="binary_crossentropy",
        metrics=["accuracy"],
    )

    print("Stage 1: Training classification head (frozen MobileNetV2 base)...")
    model.fit(train_ds, validation_data=val_ds, epochs=max(2, epochs // 2))

    # Stage 2: Fine-tune top layers of MobileNetV2
    base_model.trainable = True
    for layer in base_model.layers[:-30]:
        layer.trainable = False

    model.compile(
        optimizer=keras.optimizers.Adam(learning_rate=1e-4),
        loss="binary_crossentropy",
        metrics=["accuracy"],
    )

    print("Stage 2: Fine-tuning top MobileNetV2 layers...")
    history = model.fit(train_ds, validation_data=val_ds, epochs=max(2, epochs - epochs // 2))

    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    model.save(IMAGE_MODEL_PATH)

    val_acc = float(history.history.get("val_accuracy", [0.0])[-1])
    meta = {
        "architecture": "MobileNetV2",
        "class_names": CLASS_NAMES,
        "img_size": list(IMG_SIZE),
        "val_accuracy": round(val_acc, 4),
        "trained_at": datetime.now(timezone.utc).isoformat(),
    }
    IMAGE_META_PATH.write_text(json.dumps(meta, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Saved MobileNetV2 model to {IMAGE_MODEL_PATH} (val_accuracy={val_acc:.4f})")


def main() -> None:
    parser = argparse.ArgumentParser(description="Train optional MobileNetV2 equipment damage classifier.")
    parser.add_argument("--data-dir", type=Path, default=BASE_DIR / "data" / "images")
    parser.add_argument("--epochs", type=int, default=12)
    parser.add_argument("--batch-size", type=int, default=16)
    args = parser.parse_args()
    train_mobilenet(args.data_dir, args.epochs, args.batch_size)


if __name__ == "__main__":
    main()
