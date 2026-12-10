import pytest
from pydantic import ValidationError

from app.config import Settings


@pytest.mark.parametrize(
    "token", ["", "short", "change-me-to-a-long-random-string", "aaaaaaaaaaaaaaaaaaaa"]
)
def test_rejects_empty_short_or_placeholder_tokens(token):
    with pytest.raises(ValidationError):
        Settings(api_token=token)


def test_accepts_random_token():
    assert Settings(api_token="3f9a1c7e5b2d4f6081a9c3e5").api_token
