"""Zero-cost, instant local Ambient Story Cinema provider."""

from app.services.video.provider import (
    StoryVideoProvider,
    StoryVideoRenderResult,
    StoryVideoSceneDraft,
)


class AmbientCinemaVideoProvider(StoryVideoProvider):
    """Generates chapter-synced Midnight Minimal animated bedtime scenes instantly."""

    @property
    def provider_name(self) -> str:
        return "ambient_cinema"

    @property
    def model_name(self) -> str:
        return "sleepflow-ambient-cinema-v1"

    async def render_story_video(
        self,
        *,
        title: str,
        scenes: list[StoryVideoSceneDraft],
        aspect_ratio: str,
    ) -> StoryVideoRenderResult:
        return StoryVideoRenderResult(
            provider=self.provider_name,
            model_name=self.model_name,
            render_mode="ambient_cinema",
            status="ready",
            video_url=None,
            disclosure=(
                "Rendered as interactive Ambient Story Cinema synchronized with your story chapters "
                "(no cloud video cost, smooth low-glare bedtime visuals)."
            ),
        )
