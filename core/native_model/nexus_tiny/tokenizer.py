"""Deterministic Unicode code-point tokenizer for the first educational model."""
from __future__ import annotations

from dataclasses import dataclass


@dataclass
class CharacterTokenizer:
    vocabulary: list[str]

    def __post_init__(self) -> None:
        if not isinstance(self.vocabulary, list) or len(self.vocabulary) < 2:
            raise ValueError("vocabulary must contain at least two unique characters")
        if any(not isinstance(character, str) or len(character) != 1 for character in self.vocabulary):
            raise ValueError("every tokenizer entry must be exactly one Unicode code point")
        if len(set(self.vocabulary)) != len(self.vocabulary):
            raise ValueError("vocabulary must contain at least two unique characters")
        self._to_id = {character: index for index, character in enumerate(self.vocabulary)}

    @classmethod
    def from_text(cls, text: str) -> "CharacterTokenizer":
        if not text:
            raise ValueError("training text is empty")
        return cls(sorted(set(text)))

    @property
    def vocab_size(self) -> int:
        return len(self.vocabulary)

    def encode(self, text: str) -> list[int]:
        if not isinstance(text, str):
            raise TypeError("text must be a string")
        try:
            return [self._to_id[character] for character in text]
        except KeyError as error:
            raise ValueError(f"character not in tokenizer vocabulary: {error.args[0]!r}") from error

    def decode(self, token_ids: list[int]) -> str:
        if not isinstance(token_ids, list) or any(not isinstance(index, int) or isinstance(index, bool) or index < 0 or index >= self.vocab_size for index in token_ids):
            raise ValueError("token id outside vocabulary")
        return "".join(self.vocabulary[index] for index in token_ids)

    def to_dict(self) -> dict:
        return {"type": "unicode-character", "version": 1, "vocabulary": self.vocabulary}

    @classmethod
    def from_dict(cls, data: dict) -> "CharacterTokenizer":
        if data.get("type") != "unicode-character" or data.get("version") != 1:
            raise ValueError("unsupported tokenizer format")
        return cls(list(data["vocabulary"]))
