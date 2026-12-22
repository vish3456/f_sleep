from abc import ABC, abstractmethod
from pathlib import Path, PurePosixPath

from app.core.exceptions import NotFoundError, ServiceUnavailableError, ValidationError


class StorageProvider(ABC):
    """Interchangeable object storage contract for generated audio assets."""

    @property
    @abstractmethod
    def provider_name(self) -> str:
        """Short identifier for the storage backend (e.g., 'local', 's3')."""

    @abstractmethod
    async def save_bytes(
        self, key: str, data: bytes, content_type: str = "audio/mpeg"
    ) -> str:
        """Persist raw bytes under the normalized object key and return the key."""

    @abstractmethod
    async def read_bytes(self, key: str) -> bytes:
        """Read and return raw bytes stored at key."""

    @abstractmethod
    async def delete(self, key: str) -> None:
        """Delete the stored object at key if it exists."""

    @abstractmethod
    def get_url(self, key: str) -> str:
        """Return a retrievable URI/URL for the stored object key."""


class LocalDiskStorageProvider(StorageProvider):
    """Local filesystem storage provider for development and automated testing."""

    def __init__(self, root_dir: Path | str) -> None:
        self._root_dir = Path(root_dir).resolve()

    @property
    def provider_name(self) -> str:
        return "local"

    def _resolve_safe_path(self, key: str) -> tuple[str, Path]:
        cleaned = key.replace("\\", "/").strip()
        if not cleaned or cleaned.startswith("/"):
            raise ValidationError("Storage key must be a non-empty relative path.")

        posix_key = PurePosixPath(cleaned)
        if posix_key.is_absolute() or ".." in posix_key.parts:
            raise ValidationError("Storage key must not traverse parent directories.")

        normalized_key = posix_key.as_posix()
        candidate = (self._root_dir / Path(*posix_key.parts)).resolve()
        try:
            candidate.relative_to(self._root_dir)
        except ValueError as exc:
            raise ValidationError("Storage key escapes the configured storage root.") from exc

        return normalized_key, candidate

    async def save_bytes(
        self, key: str, data: bytes, content_type: str = "audio/mpeg"
    ) -> str:
        normalized_key, path = self._resolve_safe_path(key)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        return normalized_key

    async def read_bytes(self, key: str) -> bytes:
        _, path = self._resolve_safe_path(key)
        if not path.is_file():
            raise NotFoundError("Stored asset not found.", details={"key": key})
        return path.read_bytes()

    async def delete(self, key: str) -> None:
        _, path = self._resolve_safe_path(key)
        if path.is_file():
            path.unlink()

    def get_url(self, key: str) -> str:
        normalized_key, _ = self._resolve_safe_path(key)
        return f"local://{normalized_key}"


class S3CompatibleStorageProvider(StorageProvider):
    """Placeholder adapter for AWS S3 / Cloudflare R2 (wired in Sprint 3)."""

    @property
    def provider_name(self) -> str:
        return "s3"

    async def save_bytes(
        self, key: str, data: bytes, content_type: str = "audio/mpeg"
    ) -> str:
        raise ServiceUnavailableError("S3/R2 storage adapter is scheduled for Sprint 3.")

    async def read_bytes(self, key: str) -> bytes:
        raise ServiceUnavailableError("S3/R2 storage adapter is scheduled for Sprint 3.")

    async def delete(self, key: str) -> None:
        raise ServiceUnavailableError("S3/R2 storage adapter is scheduled for Sprint 3.")

    def get_url(self, key: str) -> str:
        raise ServiceUnavailableError("S3/R2 storage adapter is scheduled for Sprint 3.")
