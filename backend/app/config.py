from pathlib import Path
from typing import List
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    botcontrol_api_token: str = ""
    botcontrol_host: str = "127.0.0.1"
    botcontrol_port: int = 8000

    robot_script_path: str = ""
    robot_working_dir: str = ""
    python_executable: str = ""
    mt5_terminal_path: str = ""

    primary_market_symbol: str = "XAUUSD"
    botcontrol_runtime_dir: str = "./runtime"
    botcontrol_demo_only: bool = True
    botcontrol_cors_origins: str = "https://localhost"

    @property
    def runtime_path(self) -> Path:
        path = Path(self.botcontrol_runtime_dir).resolve()
        path.mkdir(parents=True, exist_ok=True)
        return path

    @property
    def cors_origins_list(self) -> List[str]:
        return [o.strip() for o in self.botcontrol_cors_origins.split(",") if o.strip()]


settings = Settings()
