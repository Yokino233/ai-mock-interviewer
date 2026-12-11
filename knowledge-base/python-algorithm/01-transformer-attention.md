# Python 算法核心考点：Transformer 与大模型基础

## 1. Scaled Dot-Product Attention
- 核心公式：`Attention(Q, K, V) = softmax(Q K^T / sqrt(d_k)) V`。
- **缩放因子 `1 / sqrt(d_k)` 的意义**：假设 Q、K 分量独立同分布且均值为 0、方差为 1，则点积方差为 `d_k`。若不缩放，点积绝对值过大，Softmax 输出趋近 one-hot，导致反向传播梯度消失。
- **复杂度**：序列长度为 N 时，标准自注意力时间与显存复杂度均为 `O(N^2)`，常见优化包括 FlashAttention、KV Cache、GQA/MQA。
