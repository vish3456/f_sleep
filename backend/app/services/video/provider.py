"""Interchangeable StoryVideoProvider interface and scene draft dataclasses."""

from abc import ABC, abstractmethod
from dataclasses import dataclass
from enum import Enum


class VideoAtmosphere(str, Enum):
    STARFIELD = "starfield"
    COSMIC_NEBULA = "cosmic_nebula"
    OCEAN_DRIFT = "ocean_drift"
    FOREST_MIST = "forest_mist"
    LANTERN_RAIN = "lantern_rain"
    AURORA_VEIL = "aurora_veil"
    DESERT_DUSK = "desert_dusk"
    TEMPLE_MOON = "temple_moon"


class VideoMotionStyle(str, Enum):
    SLOW_DRIFT = "slow_drift"
    GENTLE_PAN = "gentle_pan"
    BREATHING_PULSE = "breathing_pulse"
    FALLING_RAIN = "falling_rain"
    DRIFTING_STARS = "drifting_stars"


@dataclass(frozen=True)
class StoryVideoSceneDraft:
    chunk_index: int
    scene_title: str
    caption: str
    visual_prompt: str
    atmosphere: VideoAtmosphere
    palette: tuple[str, str, str]
    motion_style: VideoMotionStyle
    duration_seconds: int


@dataclass(frozen=True)
class StoryVideoRenderResult:
    provider: str
    model_name: str
    render_mode: str  # ambient_cinema | veo_clip
    status: str  # ready | rendering | failed
    video_url: str | None = None
    external_operation_name: str | None = None
    disclosure: str | None = None
    error_message: str | None = None


class StoryVideoProvider(ABC):
    """Contract implemented by local ambient storyboard and cloud video renderers."""

    @property
    @abstractmethod
    def provider_name(self) -> str:
        """Short identifier (e.g., 'ambient_cinema', 'veo')."""

    @property
    @abstractmethod
    def model_name(self) -> str:
        """Model or engine identifier stored with story_videos."""

    @abstractmethod
    async def render_story_video(
        self,
        *,
        title: str,
        scenes: list[StoryVideoSceneDraft],
        aspect_ratio: str,
    ) -> StoryVideoRenderResult:
        """Start or immediately finish rendering a bedtime story video."""

    async def poll_operation(self, operation_name: str) -> StoryVideoRenderResult:
        raise NotImplementedError(
            f"Video provider '{self.provider_name}' does not support async operation polling."
        )
