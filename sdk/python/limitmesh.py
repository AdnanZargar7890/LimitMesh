"""LimitMesh HTTP client."""
import json
from urllib.error import HTTPError
from urllib.request import Request, urlopen


class LimitMesh:
    def __init__(self, url, api_key, timeout=2):
        self.url = url.rstrip("/") + "/api/ratelimit/check"
        self.api_key = api_key
        self.timeout = timeout

    def check(self, key, tokens=1):
        payload = {"key": key, "tokens": tokens, "apiKey": self.api_key}
        request = Request(self.url, data=json.dumps(payload).encode(),
                          headers={"Content-Type": "application/json"})
        try:
            response = urlopen(request, timeout=self.timeout)
        except HTTPError as error:
            if error.code != 429:
                raise
            response = error
        with response:
            allowed = json.load(response)["allowed"]
            if response.status not in (200, 429) or allowed is not (response.status == 200):
                raise ValueError("Invalid LimitMesh response")
            return allowed
