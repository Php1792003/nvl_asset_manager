# ai-service/app/main.py
"""FastAPI entrypoint for the School Asset Manager AI service."""

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI, File, HTTPException, UploadFile

from app.image_classifier import ImageDamageClassifier
from app.predictor import FailurePredictor
from app.schemas import (
    ClassifyImageResponse,
    HealthResponse,
    PredictFailureRequest,
    PredictFailureResponse,
)

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s - %(message)s",
)

MAX_IMAGE_BYTES = 5 * 1024 * 1024
ALLOWED_IMAGE_TYPES = {"image/jpeg", "image/png", "image/webp"}

predictor = FailurePredictor()
image_classifier = ImageDamageClassifier()


@asynccontextmanager
async def lifespan(_app: FastAPI):
    predictor.load_or_bootstrap()
    image_classifier.try_load()
    yield


app = FastAPI(
    title="School Asset Manager AI Service",
    description="Equipment 30-day failure risk prediction (GradientBoosting) and optional image damage classification (MobileNetV2).",
    version="1.0.0",
    lifespan=lifespan,
)


@app.get("/health", response_model=HealthResponse)
def health() -> HealthResponse:
    return HealthResponse(
        status="ok" if predictor.is_loaded else "degraded",
        failure_model_loaded=predictor.is_loaded,
        image_model_loaded=image_classifier.is_loaded,
        data_source=predictor.data_source,
        trained_at=predictor.trained_at,
    )


@app.post("/api/predict-failure", response_model=PredictFailureResponse)
def predict_failure(payload: PredictFailureRequest) -> PredictFailureResponse:
    try:
        return predictor.predict(payload)
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Prediction failed: {exc}") from exc


@app.post("/api/classify-image", response_model=ClassifyImageResponse)
async def classify_image(file: UploadFile = File(...)) -> ClassifyImageResponse:
    if not image_classifier.is_loaded:
        raise HTTPException(
            status_code=503,
            detail="Image classification model is not enabled or trained on this instance.",
        )

    if file.content_type and file.content_type.lower() not in ALLOWED_IMAGE_TYPES:
        raise HTTPException(status_code=400, detail="Only JPG, PNG or WEBP images are supported.")

    data = await file.read()
    if not data:
        raise HTTPException(status_code=400, detail="Uploaded image file is empty.")
    if len(data) > MAX_IMAGE_BYTES:
        raise HTTPException(status_code=413, detail="Image exceeds 5MB limit.")

    try:
        result = image_classifier.classify(data)
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"Could not process image: {exc}") from exc

    if result is None:
        raise HTTPException(status_code=503, detail="Image classifier unavailable.")
    return result
