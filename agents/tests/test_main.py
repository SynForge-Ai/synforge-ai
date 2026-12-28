from fastapi.testclient import TestClient

from app.main import app


def test_agent_service_starts() -> None:
    with TestClient(app) as client:
        response = client.get("/openapi.json")

    assert response.status_code == 200
    assert response.json()["info"]["title"] == "SynForge AI Agents"
