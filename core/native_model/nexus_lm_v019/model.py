"""Pre-LayerNorm decoder-only Transformer for NEXUS v0.19."""
from __future__ import annotations

from dataclasses import asdict, dataclass
import math

import torch
from torch import nn
from torch.nn import functional as F


@dataclass(frozen=True)
class ModelConfig:
    vocab_size: int
    block_size: int = 128
    d_model: int = 128
    n_heads: int = 4
    n_layers: int = 4
    dropout: float = 0.1

    def validate(self) -> None:
        ints = {"vocab_size": self.vocab_size, "block_size": self.block_size,
                "d_model": self.d_model, "n_heads": self.n_heads, "n_layers": self.n_layers}
        if any(not isinstance(v, int) or isinstance(v, bool) for v in ints.values()):
            raise ValueError("model dimensions must be integers")
        if not 259 <= self.vocab_size <= 16_643:
            raise ValueError("vocab_size must be between 259 and 16643")
        if not 16 <= self.block_size <= 2048:
            raise ValueError("block_size must be between 16 and 2048")
        if not 32 <= self.d_model <= 1024 or not 1 <= self.n_heads <= 16 or self.d_model % self.n_heads:
            raise ValueError("d_model must be 32–1024 and divisible by n_heads (1–16)")
        if not 1 <= self.n_layers <= 16:
            raise ValueError("n_layers must be between 1 and 16")
        if not isinstance(self.dropout, (int, float)) or isinstance(self.dropout, bool) or not math.isfinite(self.dropout) or not 0 <= self.dropout < 1:
            raise ValueError("dropout must be finite and in [0, 1)")

    def to_dict(self) -> dict:
        return asdict(self)


class CausalSelfAttention(nn.Module):
    def __init__(self, config: ModelConfig) -> None:
        super().__init__()
        self.n_heads = config.n_heads
        self.head_dim = config.d_model // config.n_heads
        self.qkv = nn.Linear(config.d_model, 3 * config.d_model, bias=False)
        self.proj = nn.Linear(config.d_model, config.d_model, bias=False)
        self.attn_dropout = config.dropout
        self.resid_dropout = nn.Dropout(config.dropout)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        batch, length, channels = x.shape
        qkv = self.qkv(x).view(batch, length, 3, self.n_heads, self.head_dim)
        q, k, v = qkv.permute(2, 0, 3, 1, 4).unbind(0)
        if hasattr(F, "scaled_dot_product_attention"):
            attended = F.scaled_dot_product_attention(
                q, k, v, attn_mask=None,
                dropout_p=self.attn_dropout if self.training else 0.0,
                is_causal=True,
            )
        else:  # Compatibility fallback for older PyTorch builds.
            scores = (q @ k.transpose(-2, -1)) / math.sqrt(self.head_dim)
            mask = torch.triu(torch.ones(length, length, device=x.device, dtype=torch.bool), diagonal=1)
            scores = scores.masked_fill(mask, torch.finfo(scores.dtype).min)
            weights = F.softmax(scores, dim=-1)
            if self.training and self.attn_dropout:
                weights = F.dropout(weights, p=self.attn_dropout)
            attended = weights @ v
        attended = attended.transpose(1, 2).contiguous().view(batch, length, channels)
        return self.resid_dropout(self.proj(attended))


class FeedForward(nn.Module):
    def __init__(self, config: ModelConfig) -> None:
        super().__init__()
        self.net = nn.Sequential(
            nn.Linear(config.d_model, 4 * config.d_model), nn.GELU(),
            nn.Linear(4 * config.d_model, config.d_model), nn.Dropout(config.dropout),
        )

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        return self.net(x)


class DecoderBlock(nn.Module):
    def __init__(self, config: ModelConfig) -> None:
        super().__init__()
        self.norm1 = nn.LayerNorm(config.d_model)
        self.attention = CausalSelfAttention(config)
        self.norm2 = nn.LayerNorm(config.d_model)
        self.feed_forward = FeedForward(config)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        x = x + self.attention(self.norm1(x))
        return x + self.feed_forward(self.norm2(x))


class NexusLanguageModel(nn.Module):
    """Small GPT-style model; all trainable weights are randomly initialized."""
    def __init__(self, config: ModelConfig) -> None:
        super().__init__()
        config.validate()
        self.config = config
        self.token_embedding = nn.Embedding(config.vocab_size, config.d_model)
        self.position_embedding = nn.Embedding(config.block_size, config.d_model)
        self.dropout = nn.Dropout(config.dropout)
        self.blocks = nn.ModuleList([DecoderBlock(config) for _ in range(config.n_layers)])
        self.final_norm = nn.LayerNorm(config.d_model)
        self.lm_head = nn.Linear(config.d_model, config.vocab_size, bias=False)
        self.lm_head.weight = self.token_embedding.weight  # Weight tying.
        for module in self.modules():
            if isinstance(module, nn.Embedding):
                nn.init.normal_(module.weight, mean=0.0, std=0.02)
            elif isinstance(module, nn.Linear) and module.weight is not self.token_embedding.weight:
                nn.init.normal_(module.weight, mean=0.0, std=0.02)
                if module.bias is not None:
                    nn.init.zeros_(module.bias)

    @staticmethod
    def _initialize(module: nn.Module) -> None:
        if isinstance(module, nn.Linear):
            nn.init.normal_(module.weight, mean=0.0, std=0.02)
            if module.bias is not None:
                nn.init.zeros_(module.bias)
        elif isinstance(module, nn.Embedding):
            nn.init.normal_(module.weight, mean=0.0, std=0.02)

    def forward(self, input_ids: torch.Tensor, targets: torch.Tensor | None = None):
        if input_ids.ndim != 2 or input_ids.dtype not in (torch.int32, torch.int64):
            raise ValueError("input_ids must be a rank-2 integer tensor")
        batch, length = input_ids.shape
        if length < 1 or length > self.config.block_size:
            raise ValueError("sequence length must be between 1 and block_size")
        if torch.any(input_ids < 0) or torch.any(input_ids >= self.config.vocab_size):
            raise ValueError("input token outside model vocabulary")
        if targets is not None:
            if targets.shape != input_ids.shape or targets.dtype not in (torch.int32, torch.int64):
                raise ValueError("targets must be an integer tensor with the same shape as input_ids")
            if targets.device != input_ids.device:
                raise ValueError("targets and input_ids must be on the same device")
            if torch.any(targets < 0) or torch.any(targets >= self.config.vocab_size):
                raise ValueError("target token outside model vocabulary")
        positions = torch.arange(length, device=input_ids.device)
        x = self.dropout(self.token_embedding(input_ids) + self.position_embedding(positions)[None, :, :])
        for block in self.blocks:
            x = block(x)
        logits = self.lm_head(self.final_norm(x))
        loss = F.cross_entropy(logits.reshape(-1, logits.size(-1)), targets.reshape(-1)) if targets is not None else None
        return logits, loss

    @torch.no_grad()
    def generate(self, input_ids: torch.Tensor, max_new_tokens: int = 128,
                 temperature: float = 0.8, top_k: int = 40, eos_id: int = 2) -> torch.Tensor:
        if input_ids.ndim != 2 or input_ids.shape[0] != 1 or input_ids.shape[1] < 1:
            raise ValueError("generation input must have shape [1, non-empty sequence]")
        if not isinstance(max_new_tokens, int) or isinstance(max_new_tokens, bool) or not 1 <= max_new_tokens <= 4096:
            raise ValueError("max_new_tokens must be an integer between 1 and 4096")
        if not isinstance(temperature, (int, float)) or isinstance(temperature, bool) or not math.isfinite(temperature) or not 0.05 <= temperature <= 2.0:
            raise ValueError("temperature must be in [0.05, 2.0]")
        if not isinstance(top_k, int) or isinstance(top_k, bool) or not 1 <= top_k <= self.config.vocab_size:
            raise ValueError("top_k must be between 1 and vocab_size")
        if torch.any(input_ids < 0) or torch.any(input_ids >= self.config.vocab_size):
            raise ValueError("generation input token outside vocabulary")
        if not isinstance(eos_id, int) or isinstance(eos_id, bool) or not 0 <= eos_id < self.config.vocab_size:
            raise ValueError("eos_id must be a valid token ID")
        was_training = self.training
        self.eval()
        output = input_ids
        for _ in range(max_new_tokens):
            context = output[:, -self.config.block_size:]
            logits, _ = self(context)
            logits = logits[:, -1, :] / float(temperature)
            values, _ = torch.topk(logits, min(top_k, logits.size(-1)))
            cutoff = values[:, -1].unsqueeze(-1)
            logits = logits.masked_fill(logits < cutoff, float("-inf"))
            probabilities = F.softmax(logits, dim=-1)
            next_token = torch.multinomial(probabilities, num_samples=1)
            output = torch.cat((output, next_token), dim=1)
            if int(next_token.item()) == eos_id:
                break
        if was_training:
            self.train()
        return output


def count_parameters(model: nn.Module) -> int:
    return sum(parameter.numel() for parameter in model.parameters() if parameter.requires_grad)
