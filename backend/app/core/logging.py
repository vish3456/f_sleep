import logging
import sys


def configure_logging(level: str = "INFO") -> None:
    """Configure structured, consistent application logging."""
    normalized_level = getattr(logging, level.upper(), logging.INFO)
    log_format = "%(asctime)s | %(levelname)s | %(name)s | %(message)s"

    root_logger = logging.getLogger()
    if not root_logger.handlers:
        handler = logging.StreamHandler(sys.stdout)
        handler.setFormatter(logging.Formatter(log_format))
        root_logger.addHandler(handler)
    else:
        for handler in root_logger.handlers:
            handler.setFormatter(logging.Formatter(log_format))

    root_logger.setLevel(normalized_level)
