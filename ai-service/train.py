# ai-service/train.py
"""
Training script for the 30-day equipment failure risk model (GradientBoostingClassifier).

Usage:
  1. Bootstrap with controlled synthetic data (when real school history is insufficient):
       python train.py

  2. Retrain on real historical CSV exported from School Asset Manager
     (GET /recommendations/export-training.csv):
       python train.py --csv /path/to/ai-training-assets.csv

Note: When initialized without real CSV data, this script generates a controlled synthetic
dataset (3,000 samples, fixed seed 42) reflecting school equipment degradation curves.
Always retrain on real school data once sufficient historical records have accumulated.
"""

import argparse
import json
from datetime import datetime, timezone
from pathlib import Path
from typing import Tuple

import joblib
import numpy as np
import pandas as pd
from sklearn.compose import ColumnTransformer
from sklearn.ensemble import GradientBoostingClassifier
from sklearn.metrics import accuracy_score, f1_score, roc_auc_score
from sklearn.model_selection import train_test_split
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import OneHotEncoder

BASE_DIR = Path(__file__).resolve().parent
MODELS_DIR = BASE_DIR / "models"
MODEL_PATH = MODELS_DIR / "failure_model.joblib"
METADATA_PATH = MODELS_DIR / "model_metadata.json"

REQUIRED_COLUMNS = [
    "age_years",
    "lifespan_years",
    "loan_count_90d",
    "repair_count_12m",
    "damage_reports_12m",
    "last_condition",
    "avg_loan_days",
    "category",
    "failed_within_30d",
]

CATEGORIES = [
    ("Máy chiếu", 6, 0.30),
    ("Laptop", 5, 0.25),
    ("Loa", 5, 0.20),
    ("Micro không dây", 4, 0.35),
    ("Máy ảnh", 6, 0.18),
    ("Thiết bị thí nghiệm", 8, 0.22),
    ("Bàn ghế", 10, -0.35),
    ("Máy tính để bàn", 6, 0.15),
    ("Máy in", 5, 0.28),
    ("Tivi thông minh", 7, -0.10),
]

CONDITIONS = ["GOOD", "FAIR", "POOR", "DAMAGED"]
CONDITION_LOGIT = {"GOOD": -0.75, "FAIR": 0.10, "POOR": 1.15, "DAMAGED": 2.40}


def generate_controlled_synthetic_dataset(n_samples: int = 3000, seed: int = 42) -> pd.DataFrame:
    """
    Generates a controlled synthetic dataset for initial model bootstrapping.
    Failure probability increases smoothly with age/lifespan ratio, repair frequency,
    recent damage reports, degraded condition, heavy loan utilization, and fragile categories.
    """
    rng = np.random.default_rng(seed)
    rows = []

    for _ in range(n_samples):
        cat_idx = int(rng.integers(0, len(CATEGORIES)))
        cat_name, lifespan, cat_bias = CATEGORIES[cat_idx]

        age_years = float(np.round(rng.uniform(0.1, lifespan * 1.45), 2))
        age_ratio = age_years / max(lifespan, 1)

        loan_count_90d = int(rng.poisson(lam=4.0 if cat_name in ("Máy chiếu", "Laptop", "Micro không dây", "Loa") else 1.5))
        repair_count_12m = int(rng.poisson(lam=0.35 + 1.4 * max(0.0, age_ratio - 0.35)))
        damage_reports_12m = int(rng.poisson(lam=0.25 + 0.9 * repair_count_12m + 0.6 * max(0.0, age_ratio - 0.5)))

        # Condition correlates realistically with wear & repairs
        wear_index = age_ratio * 1.4 + repair_count_12m * 0.45 + damage_reports_12m * 0.40 + rng.normal(0, 0.45)
        if wear_index < 1.1:
            last_condition = "GOOD"
        elif wear_index < 2.1:
            last_condition = "FAIR"
        elif wear_index < 3.1:
            last_condition = "POOR"
        else:
            last_condition = "DAMAGED"

        avg_loan_days = float(np.round(np.clip(rng.normal(loc=7.0, scale=4.0), 1.0, 30.0), 2))

        logit = (
            -2.45
            + 1.85 * min(age_ratio, 1.5)
            + 0.72 * min(repair_count_12m, 5)
            + 0.58 * min(damage_reports_12m, 5)
            + CONDITION_LOGIT[last_condition]
            + 0.06 * min(loan_count_90d, 15)
            + 0.025 * max(0.0, avg_loan_days - 7.0)
            + cat_bias
            + float(rng.normal(0.0, 0.35))
        )
        prob = 1.0 / (1.0 + np.exp(-logit))
        failed_within_30d = int(rng.random() < prob)

        rows.append(
            {
                "age_years": age_years,
                "lifespan_years": lifespan,
                "loan_count_90d": loan_count_90d,
                "repair_count_12m": repair_count_12m,
                "damage_reports_12m": damage_reports_12m,
                "last_condition": last_condition,
                "avg_loan_days": avg_loan_days,
                "category": cat_name,
                "failed_within_30d": failed_within_30d,
            }
        )

    return pd.DataFrame(rows)


def engineer_features(df: pd.DataFrame) -> pd.DataFrame:
    """Adds domain-derived numerical ratios before model fitting or prediction."""
    out = df.copy()
    out["lifespan_years"] = out["lifespan_years"].clip(lower=1)
    out["age_ratio"] = (out["age_years"] / out["lifespan_years"]).clip(lower=0.0, upper=3.0)
    out["incident_total_12m"] = out["repair_count_12m"] + out["damage_reports_12m"]
    return out


def build_pipeline() -> Pipeline:
    numeric_features = [
        "age_years",
        "lifespan_years",
        "age_ratio",
        "loan_count_90d",
        "repair_count_12m",
        "damage_reports_12m",
        "incident_total_12m",
        "avg_loan_days",
    ]
    categorical_features = ["last_condition", "category"]

    preprocessor = ColumnTransformer(
        transformers=[
            ("num", "passthrough", numeric_features),
            ("cat", OneHotEncoder(handle_unknown="ignore"), categorical_features),
        ]
    )

    classifier = GradientBoostingClassifier(
        n_estimators=160,
        learning_rate=0.07,
        max_depth=3,
        subsample=0.85,
        random_state=42,
    )

    return Pipeline(steps=[("preprocessor", preprocessor), ("classifier", classifier)])


def load_training_data(csv_path: Path | None) -> Tuple[pd.DataFrame, str]:
    if csv_path is not None:
        df = pd.read_csv(csv_path)
        missing = [c for c in REQUIRED_COLUMNS if c not in df.columns]
        if missing:
            raise ValueError(f"CSV is missing required columns: {missing}")
        df = df.dropna(subset=REQUIRED_COLUMNS).copy()
        if len(df) < 30 or df["failed_within_30d"].nunique() < 2:
            print(
                f"[WARN] Real CSV has only {len(df)} rows or a single class; "
                "blending with controlled synthetic samples for stable training."
            )
            synth = generate_controlled_synthetic_dataset(n_samples=1500, seed=42)
            df = pd.concat([df, synth], ignore_index=True)
            return df, f"hybrid({csv_path.name}+synthetic)"
        return df, f"csv({csv_path.name})"

    return generate_controlled_synthetic_dataset(n_samples=3000, seed=42), "synthetic_bootstrap_v1"


def train_and_save(csv_path: Path | None = None) -> dict:
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    df, data_source = load_training_data(csv_path)
    df_feat = engineer_features(df)

    feature_cols = [c for c in df_feat.columns if c != "failed_within_30d"]
    X = df_feat[feature_cols]
    y = df_feat["failed_within_30d"].astype(int)

    X_train, X_test, y_train, y_test = train_test_split(
        X, y, test_size=0.2, random_state=42, stratify=y
    )

    pipeline = build_pipeline()
    pipeline.fit(X_train, y_train)

    proba_test = pipeline.predict_proba(X_test)[:, 1]
    preds_test = (proba_test >= 0.5).astype(int)

    metrics = {
        "accuracy": round(float(accuracy_score(y_test, preds_test)), 4),
        "f1_score": round(float(f1_score(y_test, preds_test)), 4),
        "roc_auc": round(float(roc_auc_score(y_test, proba_test)), 4),
    }

    joblib.dump(pipeline, MODEL_PATH)

    metadata = {
        "model_type": "GradientBoostingClassifier",
        "data_source": data_source,
        "total_samples": int(len(df)),
        "positive_rate": round(float(y.mean()), 4),
        "metrics": metrics,
        "trained_at": datetime.now(timezone.utc).isoformat(),
    }
    METADATA_PATH.write_text(json.dumps(metadata, ensure_ascii=False, indent=2), encoding="utf-8")

    print(f"Saved model to {MODEL_PATH}")
    print(f"Metadata: {json.dumps(metadata, ensure_ascii=False)}")
    return metadata


def main() -> None:
    parser = argparse.ArgumentParser(description="Train equipment failure prediction model.")
    parser.add_argument("--csv", type=Path, default=None, help="Optional path to real historical CSV dataset.")
    args = parser.parse_args()
    train_and_save(args.csv)


if __name__ == "__main__":
    main()
