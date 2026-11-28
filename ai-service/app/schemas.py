# ai-service/app/schemas.py
"""Pydantic request and response schemas for the School Asset AI service."""

from typing import List, Literal, Optional
from pydantic import BaseModel, Field


class PredictFailureRequest(BaseModel):
    age_years: float = Field(..., ge=0.0, le=50.0, description="Asset age in years")
    lifespan_years: int = Field(..., ge=1, le=50, description="Expected useful lifespan in years")
    loan_count_90d: int = Field(..., ge=0, description="Number of loans in the last 90 days")
    repair_count_12m: int = Field(..., ge=0, description="Number of repairs in the last 12 months")
    damage_reports_12m: int = Field(..., ge=0, description="Number of damage reports in the last 12 months")
    last_condition: Literal["GOOD", "FAIR", "POOR", "DAMAGED"] = Field(
        default="GOOD", description="Condition on latest return or inspection"
    )
    avg_loan_days: float = Field(..., ge=0.0, description="Average loan duration in days")
    category: str = Field(..., min_length=1, max_length=120, description="Equipment category name")


class PredictFailureResponse(BaseModel):
    failure_probability_30d: float = Field(..., ge=0.0, le=1.0)
    risk_level: Literal["LOW", "MEDIUM", "HIGH"]
    top_factors: List[str]


class ClassifyImageResponse(BaseModel):
    label: Literal["NORMAL", "DAMAGED"]
    confidence: float = Field(..., ge=0.0, le=1.0)


class HealthResponse(BaseModel):
    status: str
    failure_model_loaded: bool
    image_model_loaded: bool
    data_source: Optional[str] = None
    trained_at: Optional[str] = None
