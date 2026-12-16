"""Loopback-only OpenAI-compatible subset for local NEXUS checkpoint testing.

This server is intentionally local by default, supports text-only non-streaming
chat completions, and has request-size limits. Do not expose it publicly without
an authenticated reverse proxy and TLS.
"""
from __future__ import annotations

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import ipaddress
import json
import math
import hmac
import os
import secrets
from pathlib import Path
from urllib.parse import urlparse

from .generate import load_model

MAX_BODY_BYTES = 65_536


def is_loopback_host(host: str) -> bool:
    if host.lower() == "localhost":
        return True
    try:
        return ipaddress.ip_address(host.split("%", 1)[0]).is_loopback
    except ValueError:
        return False


class Runtime:
    def __init__(self, checkpoint: str, device: str = "auto") -> None:
        self.model, self.tokenizer, self.payload, self.device = load_model(checkpoint, device)

    def complete(self, messages: list[dict], *, max_tokens: int, temperature: float, top_k: int) -> tuple[str, int, int]:
        if not isinstance(messages, list) or not 1 <= len(messages) <= 24:
            raise ValueError("messages must be a list containing 1–24 items")
        rendered = []
        for index, message in enumerate(messages):
            if not isinstance(message, dict) or message.get("role") not in {"system", "user", "assistant"}:
                raise ValueError(f"messages[{index}] has an unsupported role")
            content = message.get("content")
            if not isinstance(content, str) or len(content) > 12_000:
                raise ValueError(f"messages[{index}].content must be text up to 12000 characters")
            rendered.append(f"### {message['role'].upper()}\n{content}\n")
        rendered.append("### ASSISTANT\n")
        prompt = "\n".join(rendered)
        from .tokenizer import BOS_ID
        import torch
        ids = self.tokenizer.encode(prompt, add_bos=True)
        if len(ids) > self.model.config.block_size:
            ids = ids[-self.model.config.block_size:]
            if ids[0] != BOS_ID:
                ids[0] = BOS_ID
        tensor = torch.tensor([ids], dtype=torch.long, device=self.device)
        output = self.model.generate(tensor, max_new_tokens=max_tokens, temperature=temperature, top_k=top_k)
        generated_ids = output[0, len(ids):].tolist()
        generated = self.tokenizer.decode(generated_ids).strip()
        return generated, len(ids), len(generated_ids)


def make_handler(runtime: Runtime, api_key: str, allowed_origins: tuple[str, ...] = ()):
    if not isinstance(api_key, str) or len(api_key) < 24:
        raise ValueError("api_key must contain at least 24 characters")

    class Handler(BaseHTTPRequestHandler):
        server_version = "NEXUSNative/0.19"

        def _json(self, status: int, payload: dict) -> None:
            body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            origin = self.headers.get("Origin")
            if origin and origin in allowed_origins:
                self.send_header("Access-Control-Allow-Origin", origin)
                self.send_header("Vary", "Origin")
            self.end_headers()
            self.wfile.write(body)

        def do_OPTIONS(self):
            origin = self.headers.get("Origin")
            self.send_response(204)
            if origin and origin in allowed_origins:
                self.send_header("Access-Control-Allow-Origin", origin)
                self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
                self.send_header("Access-Control-Allow-Headers", "Content-Type, Authorization")
                self.send_header("Vary", "Origin")
            self.end_headers()

        def do_GET(self):
            if urlparse(self.path).path == "/health":
                self._json(200, {"status": "ok", "model": runtime.payload.get("model_id"),
                                 "capability": "experimental-base-language-model"})
            else:
                self._json(404, {"error": {"message": "not found", "type": "not_found"}})

        def do_POST(self):
            if urlparse(self.path).path != "/v1/chat/completions":
                self._json(404, {"error": {"message": "not found", "type": "not_found"}})
                return
            length_header = self.headers.get("Content-Length", "")
            try:
                length = int(length_header)
            except ValueError:
                self._json(411, {"error": {"message": "Content-Length is required", "type": "invalid_request_error"}})
                return
            if length < 1 or length > MAX_BODY_BYTES:
                self._json(413, {"error": {"message": "request body exceeds 64 KiB limit", "type": "invalid_request_error"}})
                return
            authorization = self.headers.get("Authorization", "")
            expected = "Bearer " + api_key
            if not hmac.compare_digest(authorization, expected):
                self._json(401, {"error": {"message": "valid bearer token required", "type": "authentication_error"}})
                return
            if self.headers.get("Content-Type", "").split(";", 1)[0].strip().lower() != "application/json":
                self._json(415, {"error": {"message": "Content-Type must be application/json", "type": "invalid_request_error"}})
                return
            try:
                payload = json.loads(self.rfile.read(length).decode("utf-8"))
                if not isinstance(payload, dict):
                    raise ValueError("request body must be a JSON object")
                if payload.get("stream", False) is not False:
                    raise ValueError("streaming is not supported by this local experimental endpoint")
                if payload.get("n", 1) != 1:
                    raise ValueError("only n=1 is supported")
                if payload.get("tools") or payload.get("tool_choice") not in (None, "none"):
                    raise ValueError("tool calling is not implemented in this native base-model endpoint")
                messages = payload.get("messages")
                if not isinstance(messages, list) or not 1 <= len(messages) <= 24:
                    raise ValueError("messages must be a list containing 1–24 items")
                for index, message in enumerate(messages):
                    if not isinstance(message, dict) or message.get("role") not in {"system", "user", "assistant"}:
                        raise ValueError(f"messages[{index}] has an unsupported role")
                    content = message.get("content")
                    if not isinstance(content, str) or len(content) > 12_000:
                        raise ValueError(f"messages[{index}].content must be text up to 12000 characters")
                max_tokens = payload.get("max_tokens", 128)
                temperature = payload.get("temperature", 0.8)
                top_k = payload.get("top_k", 40)
                if not isinstance(max_tokens, int) or isinstance(max_tokens, bool) or not 1 <= max_tokens <= 512:
                    raise ValueError("max_tokens must be an integer between 1 and 512")
                if not isinstance(temperature, (int, float)) or isinstance(temperature, bool) or not math.isfinite(temperature) or not 0.05 <= temperature <= 2.0:
                    raise ValueError("temperature must be finite and between 0.05 and 2.0")
                if not isinstance(top_k, int) or isinstance(top_k, bool) or not 1 <= top_k <= runtime.model.config.vocab_size:
                    raise ValueError("top_k is outside the model vocabulary")
                generated, prompt_tokens, completion_tokens = runtime.complete(messages, max_tokens=max_tokens,
                                                          temperature=float(temperature), top_k=top_k)
                self._json(200, {
                    "id": "nexus-local-completion", "object": "chat.completion",
                    "created": 0, "model": runtime.payload.get("model_id"),
                    "choices": [{"index": 0, "message": {"role": "assistant", "content": generated},
                                 "finish_reason": "length"}],
                    "usage": {"prompt_tokens": prompt_tokens, "completion_tokens": completion_tokens,
                              "total_tokens": prompt_tokens + completion_tokens},
                    "nexus_warning": "This is an experimental base language model, not a trained assistant."
                })
            except (UnicodeDecodeError, json.JSONDecodeError, ValueError, TypeError) as exc:
                self._json(400, {"error": {"message": str(exc), "type": "invalid_request_error"}})
            except Exception as exc:
                self._json(500, {"error": {"message": "inference failed: " + str(exc)[:240], "type": "server_error"}})

        def log_message(self, fmt, *args):
            # Avoid logging prompts or user text.
            return
    return Handler


def main(argv: list[str] | None = None) -> int:
    import argparse
    parser = argparse.ArgumentParser(description="Serve a local NEXUS v0.19 checkpoint (text-only, experimental).")
    parser.add_argument("--checkpoint", required=True)
    parser.add_argument("--host", default="127.0.0.1", help="Defaults to loopback. Public binding is not recommended.")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--device", choices=["auto", "cpu", "cuda"], default="auto")
    parser.add_argument("--allow-origin", action="append", default=[], help="Exact browser origin allowed by CORS; repeat as needed.")
    parser.add_argument("--api-key", default=os.environ.get("NEXUS_NATIVE_API_KEY"), help="Bearer token (minimum 24 characters); when omitted, a random key is generated and printed once.")
    parser.add_argument("--unsafe-public", action="store_true", help="Explicitly allow non-loopback binding; use only behind authenticated TLS reverse proxy.")
    args = parser.parse_args(argv)
    if not 1 <= args.port <= 65535:
        parser.error("port must be between 1 and 65535")
    if not is_loopback_host(args.host) and not args.unsafe_public:
        parser.error("non-loopback binding is disabled by default; use --unsafe-public only behind authentication and TLS")
    api_key = args.api_key or secrets.token_urlsafe(32)
    if len(api_key) < 24:
        parser.error("--api-key / NEXUS_NATIVE_API_KEY must contain at least 24 characters")
    runtime = Runtime(args.checkpoint, args.device)
    server = ThreadingHTTPServer((args.host, args.port), make_handler(runtime, api_key, tuple(args.allow_origin)))
    print(f"NEXUS local inference ready at http://{args.host}:{args.port}")
    print(f"Model: {runtime.payload.get('model_id')} | checkpoint is experimental")
    print(f"Bearer API key (copy now; not saved): {api_key}")
    if not is_loopback_host(args.host):
        print("WARNING: server is bound beyond loopback. Authentication and TLS must be enforced by a trusted reverse proxy.")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
