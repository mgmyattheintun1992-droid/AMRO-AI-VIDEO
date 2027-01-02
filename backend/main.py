import os
from typing import Optional

from dotenv import load_dotenv
from fastapi import FastAPI, HTTPException, Query
from fastapi.middleware.cors import CORSMiddleware
from google import genai
from google.genai import types
from pydantic import BaseModel

load_dotenv()

app = FastAPI(title="AMRO-AI-VIDEO Backend")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


def get_client() -> genai.Client:
    api_key = os.getenv("GEMINI_API_KEY") or os.getenv("GOOGLE_API_KEY")
    if not api_key:
        raise HTTPException(
            status_code=500,
            detail="GEMINI_API_KEY is not set in Render Environment Variables.",
        )
    return genai.Client(api_key=api_key)


class ScriptRequest(BaseModel):
    topic: str
    duration_seconds: int = 8
    language: str = "Burmese"


class VideoRequest(BaseModel):
    prompt: str
    aspect_ratio: Optional[str] = "16:9"
    model: Optional[str] = "veo-3.1-generate-preview"


@app.get("/")
def read_root():
    has_key = bool(os.getenv("GEMINI_API_KEY") or os.getenv("GOOGLE_API_KEY"))
    return {
        "status": "ok",
        "service": "AMRO-AI-VIDEO",
        "gemini_api_key_configured": has_key,
    }


@app.get("/health")
def health_check():
    return {"status": "healthy"}


@app.post("/generate-script")
def generate_script(req: ScriptRequest):
    client = get_client()
    try:
        response = client.models.generate_content(
            model="gemini-2.5-flash",
            contents=[
                (
                    f"Create a concise {req.duration_seconds}-second AI video prompt "
                    f"and narration script in {req.language} for the topic: {req.topic}. "
                    "Return clear visual scene directions."
                )
            ],
        )
        return {"script": response.text}
    except Exception as e:
        raise HTTPException(status_code=500, detail=str(e))


@app.post("/generate-video")
def generate_video(req: VideoRequest):
    client = get_client()
    try:
        config = types.GenerateVideosConfig(
            aspect_ratio=req.aspect_ratio or "16:9",
        )
        operation = client.models.generate_videos(
            model=req.model or "veo-3.1-generate-preview",
            prompt=req.prompt,
            config=config,
        )
        return {
            "status": "processing",
            "operation_name": operation.name,
            "done": bool(operation.done),
        }
    except Exception as e:
        raise HTTPException(status_code=500, detail=str(e))


@app.get("/video-status")
def video_status(operation_name: str = Query(...)):
    client = get_client()
    try:
        operation = types.GenerateVideosOperation(name=operation_name)
        operation = client.operations.get(operation)
        if not operation.done:
            return {"status": "processing", "done": False}

        if operation.error:
            return {"status": "failed", "done": True, "error": str(operation.error)}

        videos = []
        if operation.response and operation.response.generated_videos:
            for item in operation.response.generated_videos:
                video_uri = getattr(item.video, "uri", None)
                if video_uri:
                    videos.append(video_uri)

        return {"status": "completed", "done": True, "videos": videos}
    except Exception as e:
        raise HTTPException(status_code=500, detail=str(e))
