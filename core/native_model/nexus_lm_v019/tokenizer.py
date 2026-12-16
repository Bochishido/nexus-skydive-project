"""Unicode-aware character tokenizer with UTF-8 byte fallback.

The vocabulary is fitted on TRAIN split text only. Any character absent from
training is represented by its UTF-8 bytes, so validation/test data never
requires expanding the vocabulary and Burmese text is supported.
"""
from __future__ import annotations

from dataclasses import dataclass

PAD_ID = 0
BOS_ID = 1
EOS_ID = 2
BYTE_OFFSET = 3
BYTE_COUNT = 256
CHAR_OFFSET = BYTE_OFFSET + BYTE_COUNT
SCHEMA = "nexus-hybrid-unicode-byte-tokenizer-v019"


@dataclass
class HybridUnicodeByteTokenizer:
    characters: list[str]

    def __post_init__(self) -> None:
        if not isinstance(self.characters, list):
            raise TypeError("characters must be a list")
        if len(self.characters) > 16_384:
            raise ValueError("character vocabulary exceeds safety limit (16384)")
        if any(not isinstance(ch, str) or len(ch) != 1 for ch in self.characters):
            raise ValueError("each vocabulary entry must be one Unicode code point")
        if len(set(self.characters)) != len(self.characters):
            raise ValueError("character vocabulary contains duplicates")
        if self.characters != sorted(self.characters, key=ord):
            raise ValueError("character vocabulary must be sorted by Unicode code point")
        self._char_to_id = {ch: CHAR_OFFSET + index for index, ch in enumerate(self.characters)}

    @classmethod
    def fit(cls, texts: list[str]) -> "HybridUnicodeByteTokenizer":
        if not isinstance(texts, list) or not texts or any(not isinstance(t, str) for t in texts):
            raise ValueError("fit requires a non-empty list of strings")
        chars = sorted(set("".join(texts)), key=ord)
        if len(chars) > 16_384:
            raise ValueError("training data has more than 16384 unique Unicode code points")
        return cls(chars)

    @property
    def vocab_size(self) -> int:
        return CHAR_OFFSET + len(self.characters)

    def encode(self, text: str, *, add_bos: bool = False, add_eos: bool = False) -> list[int]:
        if not isinstance(text, str):
            raise TypeError("text must be a string")
        ids: list[int] = [BOS_ID] if add_bos else []
        for char in text:
            known = self._char_to_id.get(char)
            if known is not None:
                ids.append(known)
            else:
                ids.extend(BYTE_OFFSET + byte for byte in char.encode("utf-8"))
        if add_eos:
            ids.append(EOS_ID)
        return ids

    def decode(self, token_ids: list[int], *, skip_special: bool = True) -> str:
        if not isinstance(token_ids, list):
            raise TypeError("token_ids must be a list")
        payload = bytearray()
        for token in token_ids:
            if not isinstance(token, int) or isinstance(token, bool) or token < 0 or token >= self.vocab_size:
                raise ValueError("token id outside tokenizer vocabulary")
            if token in (PAD_ID, BOS_ID, EOS_ID):
                if skip_special:
                    continue
                continue
            if BYTE_OFFSET <= token < CHAR_OFFSET:
                payload.append(token - BYTE_OFFSET)
            else:
                payload.extend(self.characters[token - CHAR_OFFSET].encode("utf-8"))
        return payload.decode("utf-8", errors="replace")

    def to_dict(self) -> dict:
        return {"schema": SCHEMA, "characters": self.characters}

    @classmethod
    def from_dict(cls, payload: dict) -> "HybridUnicodeByteTokenizer":
        if not isinstance(payload, dict) or payload.get("schema") != SCHEMA:
            raise ValueError("unsupported tokenizer schema")
        chars = payload.get("characters")
        if not isinstance(chars, list):
            raise ValueError("tokenizer characters are missing")
        return cls(list(chars))
