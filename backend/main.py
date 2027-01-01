from fastapi import FastAPI

app = FastAPI(title="AMRO-AI-VIDEO Backend")


@app.get("/")
def read_root():
    return {"status": "ok", "service": "AMRO-AI-VIDEO"}


@app.get("/health")
def health_check():
    return {"status": "healthy"}
  
