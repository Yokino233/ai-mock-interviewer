# Java 后端核心考点：Spring 与 JVM

## 1. Spring IOC 容器
- **核心流程**：`refresh()` 中依次完成 `obtainFreshBeanFactory`、`invokeBeanFactoryPostProcessors`（解析配置类、注册 BeanDefinition）、`registerBeanPostProcessors`、`finishBeanFactoryInitialization`（实例化所有非懒加载单例）。
- **BeanDefinition**：配置类 / XML / 注解扫描的产物，描述类名、作用域、是否懒加载、构造参数、属性值等元信息；`BeanFactoryPostProcessor` 可在实例化前修改它。
- **依赖注入**：`populateBean` 阶段按类型或名称解析依赖，`@Autowired` 由 `AutowiredAnnotationBeanPostProcessor` 处理，`@Resource` 由 `CommonAnnotationBeanPostProcessor` 处理。

## 2. Bean 生命周期关键节点
1. 实例化（构造器 / 工厂方法）
2. 属性填充（依赖注入）
3. `Aware` 接口回调（`BeanNameAware`、`BeanFactoryAware`、`ApplicationContextAware`）
4. `BeanPostProcessor#postProcessBeforeInitialization`
5. `@PostConstruct` → `InitializingBean#afterPropertiesSet` → `init-method`
6. `BeanPostProcessor#postProcessAfterInitialization`（AOP 代理在此织入）
7. 使用
8. `@PreDestroy` → `DisposableBean#destroy` → `destroy-method`

## 3. AOP 与代理
- **动态代理选择**：目标类实现了接口默认用 JDK Proxy；无接口用 CGLIB 生成子类（Spring Boot 2.x 起默认 `proxyTargetClass=true`，统一用 CGLIB）。
- **通知顺序**：`@Around` 前置 → `@Before` → 目标方法 → `@Around` 后置 → `@AfterReturning` / `@AfterThrowing` → `@After`。
- **失效场景**：同类内部方法自调用不走代理，事务与缓存注解失效；`private` / `final` 方法无法被代理；解法是注入自身代理、`AopContext.currentProxy()` 或拆分 Bean。

## 4. 循环依赖与三级缓存
- `singletonObjects`（成品）、`earlySingletonObjects`（早期引用）、`singletonFactories`（`ObjectFactory`，用于生成 AOP 早期代理）。
- A 依赖 B、B 依赖 A：A 实例化后把工厂放入三级缓存 → 填充属性时触发 B 的创建 → B 需要 A，从三级缓存拿到 A 的早期引用（必要时提前创建代理）→ B 完成 → A 完成。
- **无法解决的情况**：构造器注入的循环依赖（实例化前就需要对方）、`prototype` 作用域、`@Async` 等后置处理器生成的代理。
- Spring Boot 2.6+ 默认禁止循环依赖，官方建议重构解耦。

## 5. JVM 运行时数据区与内存溢出
- **线程私有**：程序计数器、虚拟机栈、本地方法栈；**线程共享**：堆、方法区（JDK 8 起为元空间，使用本地内存）。
- **常见 OOM**：堆溢出（对象过多 / 内存泄漏）、元空间溢出（动态生成类过多，如 CGLIB）、栈溢出（递归过深）、直接内存溢出（Netty 堆外缓存未释放）。
- **排查手段**：`jps` 找进程 → `jstat -gcutil` 看 GC 频率与耗时 → `jmap -histo` / `jmap -dump` 分析对象分布（MAT）→ `jstack` 看线程栈与死锁 → `Arthas` 在线诊断（`dashboard`、`trace`、`watch`）。

## 6. 垃圾回收与调优
- **分代假设**：绝大多数对象朝生夕灭；新生代 Eden : Survivor = 8 : 1 : 1，复制算法；老年代用标记-整理或标记-清除。
- **对象晋升**：Survivor 年龄达到 `-XX:MaxTenuringThreshold`（默认 15）、动态年龄判定（同龄对象总和超过 Survivor 一半）、大对象直接进老年代。
- **回收器演进**：Serial → Parallel（吞吐优先）→ CMS（低延迟，已废弃）→ G1（Region 化，可设置 `-XX:MaxGCPauseMillis`）→ ZGC / Shenandoah（亚毫秒停顿，适合大堆）。
- **调优顺序**：先确认是「内存泄漏」还是「参数不合理」——泄漏要改代码，参数问题再调 `-Xmx`、新生代比例、回收器选择，并用压测对比 GC 日志（`-Xlog:gc*`）。

## 7. 优秀回答范例（评分基准）
> 优秀回答能把 Spring 的扩展点（BeanPostProcessor、BeanFactoryPostProcessor）讲清楚其被调用的时机与用途，把循环依赖讲成「三级缓存各自解决什么问题」而不是背结论；JVM 部分能区分内存泄漏与参数不当，并给出从 `jstat` 到 MAT 的完整排查链路。
