# Java 后端核心考点：并发容器与锁优化

## 1. ConcurrentHashMap (JDK 1.7 vs JDK 1.8)
- **JDK 1.7**：采用 `Segment` 分段锁（继承 `ReentrantLock`），默认并发度为 16，锁粒度是整个 Segment 数组片段。
- **JDK 1.8**：取消 `Segment`，底层改为 `Node[] + 链表 + 红黑树`。初始化和空桶插入采用 **CAS**，发生哈希冲突时仅对当前桶的头节点加 **`synchronized`** 锁，并发度提升至哈希桶数量级别。
- **为什么改用 synchronized**：JDK 1.6 之后 JVM 对 `synchronized` 做了偏向锁、轻量级锁、自旋锁、锁消除等大量优化，性能与 `ReentrantLock` 持平且内存开销更小。

## 2. 优秀回答范例（评分基准）
> 优秀的回答应先点明底层数据结构演进，再对比锁粒度变化（Segment → 桶头节点），最后补充 `volatile` 保证可见性及多线程协同扩容（`ForwardingNode`）机制。
