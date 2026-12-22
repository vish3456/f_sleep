import asyncio

import pytest

from app.core.exceptions import NotFoundError, ServiceUnavailableError, ValidationError
from app.services.storage.provider import (
    LocalDiskStorageProvider,
    S3CompatibleStorageProvider,
)


def test_local_disk_storage_save_read_url_delete(tmp_path):
    provider = LocalDiskStorageProvider(tmp_path)
    assert provider.provider_name == "local"

    key = asyncio.run(provider.save_bytes("sessions/abc/chunk-0.mp3", b"calm-audio"))
    assert key == "sessions/abc/chunk-0.mp3"
    assert provider.get_url(key) == "local://sessions/abc/chunk-0.mp3"
    assert asyncio.run(provider.read_bytes(key)) == b"calm-audio"

    asyncio.run(provider.delete(key))
    with pytest.raises(NotFoundError):
        asyncio.run(provider.read_bytes(key))


def test_local_disk_storage_blocks_path_traversal(tmp_path):
    provider = LocalDiskStorageProvider(tmp_path)
    for bad_key in ("../escape.mp3", "a/../../escape.mp3", "/absolute.mp3", ""):
        with pytest.raises(ValidationError):
            asyncio.run(provider.save_bytes(bad_key, b"x"))


def test_s3_provider_stub_raises_service_unavailable():
    provider = S3CompatibleStorageProvider()
    assert provider.provider_name == "s3"
    with pytest.raises(ServiceUnavailableError):
        asyncio.run(provider.save_bytes("a.mp3", b"x"))
