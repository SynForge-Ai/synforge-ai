from fastapi import FastAPI

from app import errors

app = FastAPI(title="SynForge AI Agents")
errors.install(app)
