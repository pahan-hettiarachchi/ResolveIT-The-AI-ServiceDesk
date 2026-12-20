from fastapi import FastAPI
from pydantic import BaseModel, Field
from sklearn.pipeline import make_pipeline
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression

# Small, synthetic teaching dataset; not production training data.
examples = {
    "NETWORK": [
        "wifi cannot connect", "internet is slow",
        "vpn connection failed", "network cable disconnected",
        "router not working", "cannot reach server network",
        "wireless connection keeps dropping", "dns resolution failure",
    ],
    "HARDWARE": [
        "laptop screen broken", "keyboard keys not working",
        "computer overheating", "printer paper jam",
        "mouse stopped working", "battery does not charge",
        "monitor flickering", "hard disk failure",
    ],
    "SOFTWARE": [
        "application crashes", "software installation fails",
        "excel file not opening", "program freezes",
        "update error", "outlook application not responding",
        "browser crashes", "application license expired",
    ],
    "ACCESS": [
        "forgot my password", "account locked",
        "permission denied", "cannot log in",
        "need folder access", "reset password request",
        "cannot access shared drive", "new user account request",
    ],
    "SECURITY": [
        "received phishing email", "suspicious login detected",
        "malware warning", "antivirus detected threat",
        "unknown attachment", "possible account compromise",
        "suspicious link in email", "unrecognized security alert",
    ],
}

texts = [text for items in examples.values() for text in items]
labels = [label for label, items in examples.items() for _ in items]

model = make_pipeline(
    TfidfVectorizer(ngram_range=(1, 2)),
    LogisticRegression(max_iter=1000, random_state=42),
)
model.fit(texts, labels)

app = FastAPI(title="ResolveIT Classifier")


class TicketText(BaseModel):
    text: str = Field(min_length=1, max_length=3200)


@app.get("/health")
def health():
    return {"status": "ok"}


@app.post("/classify")
def classify(data: TicketText):
    probabilities = model.predict_proba([data.text])[0]
    best = int(probabilities.argmax())
    score = float(probabilities[best])
    category = str(model.classes_[best]) if score >= 0.30 else "OTHER"
    return {"category": category, "score": round(score, 3)}
