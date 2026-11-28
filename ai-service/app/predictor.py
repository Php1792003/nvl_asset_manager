# ai-service/app/predictor.py
"""Loads the scikit-learn GradientBoosting failure model and produces risk predictions + Vietnamese explanations."""

import json
import logging
from pathlib import Path
from typing import List, Optional, Tuple

import joblib
import pandas as pd

from app.schemas import PredictFailureRequest, PredictFailureResponse
from train import METADATA_PATH, MODEL_PATH, engineer_features, train_and_save

logger = logging.getLogger(__name__)

CONDITION_LABELS_VI = {
    "GOOD": "Tốt",
    "FAIR": "Khá",
    "POOR": "Kém",
    "DAMAGED": "Hư hỏng",
}


class FailurePredictor:
    def __init__(self, model_path: Path = MODEL_PATH, metadata_path: Path = METADATA_PATH) -> None:
        self.model_path = model_path
        self.metadata_path = metadata_path
        self.pipeline = None
        self.metadata: dict = {}

    def load_or_bootstrap(self) -> None:
        if not self.model_path.exists():
            logger.info("Failure model not found at %s; bootstrapping via train.py...", self.model_path)
            self.metadata = train_and_save(None)
        self.pipeline = joblib.load(self.model_path)
        if self.metadata_path.exists():
            self.metadata = json.loads(self.metadata_path.read_text(encoding="utf-8"))
        logger.info("Loaded failure prediction model (source=%s)", self.metadata.get("data_source"))

    @property
    def is_loaded(self) -> bool:
        return self.pipeline is not None

    @property
    def data_source(self) -> Optional[str]:
        return self.metadata.get("data_source")

    @property
    def trained_at(self) -> Optional[str]:
        return self.metadata.get("trained_at")

    def predict(self, req: PredictFailureRequest) -> PredictFailureResponse:
        if self.pipeline is None:
            self.load_or_bootstrap()

        row = pd.DataFrame(
            [
                {
                    "age_years": req.age_years,
                    "lifespan_years": req.lifespan_years,
                    "loan_count_90d": req.loan_count_90d,
                    "repair_count_12m": req.repair_count_12m,
                    "damage_reports_12m": req.damage_reports_12m,
                    "last_condition": req.last_condition,
                    "avg_loan_days": req.avg_loan_days,
                    "category": req.category,
                }
            ]
        )
        row_feat = engineer_features(row)
        prob = float(self.pipeline.predict_proba(row_feat)[0][1])
        prob = round(max(0.0, min(1.0, prob)), 4)

        if prob >= 0.60:
            risk_level = "HIGH"
        elif prob >= 0.30:
            risk_level = "MEDIUM"
        else:
            risk_level = "LOW"

        top_factors = self._explain_factors(req)
        return PredictFailureResponse(
            failure_probability_30d=prob,
            risk_level=risk_level,
            top_factors=top_factors,
        )

    def _explain_factors(self, req: PredictFailureRequest) -> List[str]:
        weighted: List[Tuple[float, str]] = []
        age_ratio = req.age_years / max(req.lifespan_years, 1)

        if req.last_condition == "DAMAGED":
            weighted.append((3.0, "Tình trạng gần nhất là Hư hỏng"))
        elif req.last_condition == "POOR":
            weighted.append((2.1, "Tình trạng thiết bị xuống mức Kém"))
        elif req.last_condition == "FAIR":
            weighted.append((0.6, "Tình trạng thiết bị ở mức Khá"))

        if age_ratio >= 1.0:
            weighted.append((2.4, f"Đã vượt tuổi thọ kỳ vọng ({req.age_years:.1f}/{req.lifespan_years} năm)"))
        elif age_ratio >= 0.70:
            pct = int(round(age_ratio * 100))
            weighted.append((1.5, f"Tuổi thiết bị đạt {pct}% tuổi thọ kỳ vọng ({req.lifespan_years} năm)"))

        if req.repair_count_12m >= 2:
            weighted.append((2.3, f"Sửa chữa nhiều lần ({req.repair_count_12m} lần trong 12 tháng)"))
        elif req.repair_count_12m == 1:
            weighted.append((1.0, "Đã phát sinh 1 lần sửa chữa trong 12 tháng qua"))

        if req.damage_reports_12m >= 2:
            weighted.append((1.9, f"Có {req.damage_reports_12m} báo hỏng trong 12 tháng qua"))
        elif req.damage_reports_12m == 1:
            weighted.append((0.9, "Có 1 lượt báo hỏng trong 12 tháng qua"))

        if req.loan_count_90d >= 6:
            weighted.append((1.1, f"Tần suất mượn cao ({req.loan_count_90d} lượt trong 90 ngày)"))

        if req.avg_loan_days >= 14.0:
            weighted.append((0.7, f"Thời gian mỗi lượt mượn kéo dài (trung bình {req.avg_loan_days:.1f} ngày)"))

        weighted.sort(key=lambda item: item[0], reverse=True)
        factors = [text for _, text in weighted[:4]]
        if not factors:
            cond_vi = CONDITION_LABELS_VI.get(req.last_condition, req.last_condition)
            factors.append(f"Tình trạng {cond_vi}, tần suất hỏng thấp và còn trong tuổi thọ sử dụng")
        return factors
