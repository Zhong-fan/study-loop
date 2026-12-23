# 注解与分层说明

这份文档解释 `backend` 中每个 Java 注解为什么出现，以及它如何把 Gateway、Controller、Service、Mapper、Feign、数据库、定时任务和测试串起来。源码里每个注解出现处的上方都有紧邻的 `// [注解]` 说明；本文给出跨层的整体关系。

## 盘点口径

本次盘点扫描 `backend/**/src/{main,test}/java/**/*.java`：

- 326 个 Java 文件，274 个含注解；
- 按短名计 59 种注解，源码里出现 60 种写法（`@DateTimeFormat` 和 `@RequestParam` 各有一个全限定名写法）；
- 1474 处注解，1474 条紧邻说明。

统计时忽略 Java 注释、字符串和文本块里的 `@`，并计入方法参数上的内联注解（例如 `@RequestParam`、`@RequestBody`、`@Valid`、`@Param`）。源码中的全限定名写法在注释里按原样写出，方便对照。

> 阅读方式：第 1 节看一次请求怎么穿过各层；第 2 节回答“为什么是这个注解”；第 3 节按层列出 59 种注解；第 4 节说明容易误写的边界和例外；第 5 节是维护约定。

## 1. 请求怎样穿过各层

```text
浏览器 / Vue 前端
        │
        ▼
Gateway（10080）
  AuthFilter：白名单、JWT、封禁/版本、管理员路径、内容模式
  身份头：X-User-Id / X-User-Role / X-Content-Owner-Id
  清理伪造头；default-filters 给转发请求带 X-Internal-Token
        │  按服务名路由
        ├──────────────────────────────┐
        ▼                              ▼
业务服务 Controller ──► Service ──► Mapper ──► 本服务 schema
        ▲                    │
        │                    └─► @FeignClient（Nacos 服务发现）──► 目标服务内部 Controller
        │
        └──── 另一条入口：上游服务通过 Feign 直接调用内部接口，不经过用户 Gateway
```

### 1.1 用户请求

浏览器请求从 Gateway 进入。Gateway 的 `AuthFilter` 做登录校验和身份注入，`X-User-Id`、`X-User-Role` 由它在验签后写入请求头；内容模式还会写 `X-Content-Owner-Id`，并检查目标用户是否有效。业务服务不再自己解析登录 token，而是从这些头建立当前请求上下文。

`AuthFilter` 的白名单目前是登录和注册；其余路径没有合法 token 会被拒绝。管理员路径另有角色判断；内容模式对练习、统计等路径有额外限制。这些规则都在网关，不在业务 Controller。

### 1.2 服务之间的调用

服务调用其他微服务时使用 `@FeignClient`。Feign 通过 Nacos 找到目标服务实例，发起 HTTP 请求，目标端通常是内部 Controller；这条调用链不经过用户 Gateway 路由。内部接口受内部令牌约束：Gateway 和 Feign 配置都会带上 `X-Internal-Token`，共享 common 模块里的 `InternalTokenFilter` 负责校验。

调用需要用户上下文的内部接口时，客户端方法通过 `@RequestHeader("X-User-Id")` 把用户 id 显式传到下游；下游再把请求头放进 `UserContext`。这样做有两个边界：不是让下游重新解析 token，也不是让下游相信请求体里的 `userId`。

### 1.3 各层负责什么

| 层 | 职责 | 不应该做什么 |
|---|---|---|
| Gateway | 鉴权、路由、身份头、内部令牌、内容模式等横切规则 | 不处理课程业务，不查业务库 |
| Controller | HTTP 路径映射、参数绑定、`@Valid` 校验、Result/文件流响应 | 不承担跨表业务编排；数据访问限于本服务 |
| Service | 业务规则、跨表编排、事务、调用 Feign | 不解析 HTTP 路径，不重复写参数绑定 |
| Mapper | 本服务数据表的读写，`@Select`/`@Param`/MyBatis-Plus 映射 | 不访问其他服务 schema，不做跨服务 JOIN |
| Feign Client | 声明跨服务 HTTP 契约、服务发现、请求头/请求体编码 | 不直接访问目标服务的数据库 |
| Job / Task | 后台解析、知识抽取、生成、补偿等长任务 | 不阻塞 HTTP 线程，不把任务状态只放内存 |
| Test | 纯规则、Mockito 隔离、用户上下文清理 | 不把 Mock 当成生产 Bean，也不依赖真实数据库 |

数据库按服务拆分：`study_auth`、`study_course`、`study_review`、`study_insight`、`study_ai`。这是“服务间用 API 通信”的具体落点；可见的服务数据源配置和初始化 SQL 都按这几个库组织。

## 2. 先看注解何时生效

注解离运行时的距离不一样：

- **编译期检查/生成代码**：`@Override` 只做编译期签名检查；`@Data`、`@Slf4j`、`@AllArgsConstructor` 由 Lombok 在编译期生成代码；`@SuppressWarnings` 只在编译期压制指定警告。它们本身不产生 Spring 路由或数据库访问。
- **应用启动期装配**：`@SpringBootApplication`、`@ComponentScan`、`@EnableDiscoveryClient`、`@EnableFeignClients`、`@EnableScheduling`、`@Configuration`、`@Bean`、`@Component`、`@Service`、`@Mapper`、`@Value`、`@ConfigurationProperties`、`@ConditionalOn...`、`@LoadBalanced`、`@PostConstruct`、`@PreDestroy` 决定启动时注册哪些 Bean、如何发现、如何注入、什么时候初始化/销毁。
- **请求运行时**：`@RestController`、`@RequestMapping` 和 `@GetMapping`/`@PostMapping`/`@PutMapping`/`@DeleteMapping`、`@RequestParam`、`@PathVariable`、`@RequestBody`、`@RequestHeader`、`@Valid`、Bean Validation 注解、`@RestControllerAdvice`、`@ExceptionHandler`。`@Transactional` 作用于运行中的 Service 方法代理，但它的边界由业务层决定。
- **文档生成**：`@Tag`、`@Operation` 只生成 OpenAPI/Swagger 文档，不参与路由、鉴权或业务。
- **测试运行**：`@Test`、`@DisplayName`、`@ExtendWith`、`@Mock`、`@AfterEach` 只在测试生命周期生效。

## 3. 按层看全部注解

### 3.1 启动、发现与基础设施

| 注解 | 主要出现位置 | 为什么用、和其他层的关系 |
|---|---|---|
| `@SpringBootApplication` | 各服务启动类 | 标记 Spring Boot 应用并启用自动配置；每个微服务是独立进程，main 里的 `SpringApplication.run` 用它启动。 |
| `@ComponentScan` | 服务启动类 | 把扫描范围扩到 `com.studyloop`；当前服务 classpath 带有共享 common 模块，这样全局异常处理、拦截器和内部鉴权配置也能被装配。 |
| `@EnableDiscoveryClient` | 服务启动类 | 启用服务注册与发现；服务实例登记到 Nacos，Gateway/Feign 才能按服务名找实例。 |
| `@EnableFeignClients` | 需要调用其他服务的启动类 | 扫描 `@FeignClient` 接口并生成代理；Service 注入接口即可调用远端，而不是手写 HTTP 客户端。 |
| `@EnableScheduling` | 服务启动/配置类 | 打开 `@Scheduled` 的处理；没有它，后台任务方法不会按周期触发。 |
| `@Configuration` | common 和服务的配置包 | 描述“如何装配”，启动时读取；不处理请求，和 Controller 的运行时职责分开。 |
| `@Bean` | `@Configuration` 中的方法 | 把方法返回值交给 Spring 容器；用于 WebClient、Feign 请求选项、分页插件等需要显式构造的对象。 |
| `@Component` | 网关过滤器、模型客户端、存储、启动初始化等 | 通用的组件注册；具体角色由包和类决定（网关过滤器、RestClient 客户端、存储实现或启动初始化），不是统一业务层。 |
| `@Value` | 构造器参数、字段 | 从环境/yml 注入单值：模型地址、密钥、开关、超时。配置集中，避免写死在业务代码。 |
| `@ConfigurationProperties` | AI 配置对象 | 按前缀 `app.ai` 批量绑定一组配置；比大量逐项 `@Value` 更适合模型/限流等成组参数。 |
| `@ConditionalOnProperty` | 存储、内部鉴权配置 | 只有开关命中时才创建 Bean；让 local/minio 存储实现或内部调用配置按环境启用，避免同类 Bean 冲突。 |
| `@ConditionalOnClass` | common 的内部鉴权 Feign 配置 | 只有类路径存在 Feign `RequestInterceptor` 时才装配；共享模块可服务不同依赖组合的服务。 |
| `@ConditionalOnWebApplication` | common 的内部鉴权 Servlet 配置 | 只在 Servlet Web 应用中装配 Filter，非 Web 进程不会误加载。 |
| `@LoadBalanced` | Gateway 的 WebClient.Builder | 让 WebClient 按服务名经 Nacos 负载均衡访问下游；它和 `@FeignClient` 是两种客户端方式。实例里用于网关内部调用，例如内容模式的目标用户校验。 |

### 3.2 HTTP、参数、服务调用与文档

| 注解 | 主要出现位置 | 为什么用、和其他层的关系 |
|---|---|---|
| `@RestController` | 各服务 Controller | 声明 HTTP 入口并让方法返回 JSON/流；请求可来自 Gateway，也可来自上游 Feign 的内部调用。具体业务通常交给 Service，数据访问限于本服务。 |
| `@RequestMapping` | Controller 类 | 类级路径前缀；请求由 Gateway 或 Feign 到达本服务后，Spring MVC 把它和方法级映射拼成完整路由。 |
| `@GetMapping` | Controller 方法、Feign 客户端方法 | Controller 上是只读 HTTP 入口；放在 `@FeignClient` 上则是对远端只读接口的声明。同一个注解在两种边界的含义不同，源码注释按所在文件区分。 |
| `@PostMapping` | Controller 方法、Feign 客户端方法 | 提交/创建类入口或远端 POST 声明；Controller 入参要先完成绑定/校验，跨服务调用则是把请求发给目标服务的内部 Controller。 |
| `@PutMapping` | Controller 方法、Feign 客户端方法 | 更新类入口或远端更新声明；映射只在协议层生效，业务是否允许更新仍由 Service 判断。 |
| `@DeleteMapping` | Controller 方法、Feign 客户端方法 | 删除类入口或远端删除声明；Controller 不因路由注解自动获得权限，权限规则仍在网关/业务层。 |
| `@RequestParam` | Controller 参数、Feign 客户端参数 | 本地是 query/form 参数绑定（含必填/默认值规则）；在 Feign 接口上则声明远端 query 参数，由 Feign 编码进 URL。 |
| `@PathVariable` | Controller 参数、Feign 客户端参数 | 本地绑定 `/{id}` 路径变量；在 Feign 接口上由客户端替换远端 URL 占位符。 |
| `@RequestBody` | Controller 参数、Feign 客户端参数 | 本地读取 JSON 并反序列化为 DTO；Feign 客户端则把参数序列化为远端请求体。校验是否触发取决于参数上是否另有 `@Valid`。 |
| `@RequestHeader` | Feign 接口参数、内部 Controller 参数 | 显式传递/读取身份和内部调用头，尤其是 `X-User-Id`；使跨服务调用继续使用同一用户上下文。 |
| `@Valid` | Controller 的请求体参数 | 触发 Jakarta Bean Validation，执行 DTO 上的校验注解；只在注解存在时触发，失败由全局异常处理转成 Result。 |
| `@RestControllerAdvice` | common 的 `GlobalExceptionHandler` | 在服务内集中处理 Controller 异常，统一成 Result，避免每个接口复制 try/catch；不跨服务处理。 |
| `@ExceptionHandler` | `GlobalExceptionHandler` 方法 | 选择要处理的异常类型；业务异常、参数校验、缺少参数、未知异常分别映射为不同结果。 |
| `@Tag` | Controller 类 | OpenAPI 文档分组；仅影响接口文档，不改变路由或鉴权。 |
| `@Operation` | Controller 方法 | OpenAPI 方法摘要；只描述接口，不作为运行时权限或业务判断依据。 |
| `@FeignClient` | 各服务客户端接口 | 声明服务名、路径、配置和区分客户端的 contextId；由 Nacos 服务发现 + OpenFeign 代理实现跨服务 HTTP 调用。目标通常是内部 Controller，不直连对方数据库。 |
| `@DateTimeFormat` | 查询/路径日期参数 | 把日期字符串按格式绑定为日期类型；这里配合请求参数使用，不参与 JSON Body 的 Jackson 反序列化。 |

### 3.3 业务、事务与持久化

| 注解 | 主要出现位置 | 为什么用、和其他层的关系 |
|---|---|---|
| `@Service` | 服务实现类 | 业务层 Bean；Controller 和别的 Service 通过接口/构造器注入调用。业务规则、跨表编排和事务边界在这一层，HTTP 参数绑定留在 Controller。 |
| `@Transactional` | Service 方法 | Spring 代理在方法外层开启/提交/回滚数据库事务，保护多表写入的一致性；本仓库让事务边界停留在 Service，不把它扩散到 Controller 或远程调用。 |
| `@Mapper` | Mapper 接口 | MyBatis 为接口生成代理；它是当前服务访问本服务 schema 的持久层入口。 |
| `@Select` | Mapper 方法 | 把 SQL 直接绑定到 Mapper 方法；复杂 SQL 显式保留便于审计，并且只访问本服务的数据表。 |
| `@Param` | Mapper 方法参数 | 给 SQL 参数命名，使 `#{name}` 不依赖 `arg0/param1` 的位置约定；动态 SQL 对可读性更敏感，因此显式命名。 |
| `@TableName` | 实体类 | MyBatis-Plus 把实体映射到物理表；服务拥有自己的 schema，服务间通过 HTTP/Feign 交互而不是跨库 JOIN。 |
| `@TableId` | 实体 id 字段 | 指定主键字段和生成策略；常见 `IdType.AUTO` 让数据库自增并在插入后回填。 |

### 3.4 数据对象与校验

| 注解 | 主要出现位置 | 为什么用、和其他层的关系 |
|---|---|---|
| `@Data` | entity、DTO、VO、配置对象 | Lombok 生成访问器、`equals/hashCode/toString`。同一个注解不代表同一种职责：entity 配合 `@TableName` 映射表，DTO 承载请求，VO 承载响应；不要把传输对象当数据库实体，也不要把实体直接当跨服务契约。 |
| `@JsonAlias` | 请求 DTO 字段 | 兼容历史/外部 JSON 字段名，反序列化时可接受多个名字；只影响请求解析，不生成数据库映射。 |
| `@NotBlank` | DTO 字符串字段 | 不能为 null 且不能只含空白；由 Controller 参数上的 `@Valid` 触发，在进入 Service 前拦截。 |
| `@NotNull` | DTO 字段 | 只保证非 null；空字符串/空集合仍可能通过，因此集合/字符串通常还要配合 `@NotEmpty` 或 `@NotBlank`。 |
| `@NotEmpty` | DTO 集合/字符串字段 | 非 null 且长度大于 0；不检查纯空白。它和 `@NotBlank` 的区别在于是检查“有没有元素”还是“有没有有效文本”。 |
| `@Size` | DTO 集合/字符串字段 | 限制长度或元素数量范围；在接口边界做第一道约束，避免超长输入进入业务和数据库。 |
| `@Min` / `@Max` | DTO 数值字段 | 数值上下界约束；由 `@Valid` 触发，和业务层语义校验分工。 |
| `@Pattern` | DTO 字符串字段 | 正则格式约束；在接口边界拦住不符合格式的值，避免 Service 重复做协议格式解析。 |

### 3.5 编译期标记与日志

| 注解 | 主要出现位置 | 为什么用、和其他层的关系 |
|---|---|---|
| `@Override` | Service 实现、过滤器/拦截器、配置回调和测试辅助方法 | Java 只做编译期签名检查，确保确实覆盖接口/父类方法；它不是 Spring 注入，也不会把方法变成 Bean。框架回调是否执行由 Gateway、Spring MVC 或配置接口决定。 |
| `@Slf4j` | 少量 Service/配置类 | Lombok 注入 SLF4J logger，让日志进入 Spring Boot 日志体系，便于跨服务排查；不改变访问控制或响应结构。 |
| `@AllArgsConstructor` | 结果/错误 VO | Lombok 生成包含全部字段的构造器，方便一次性构造值对象；它不是 Spring 的构造器注入，也不影响 JSON 字段匹配。 |
| `@SuppressWarnings` | 一处泛型转换 | 只在编译期压制指定警告；运行时不提供任何安全保证，类型安全由当前上下文负责。 |

### 3.6 后台任务生命周期

| 注解 | 主要出现位置 | 为什么用、和其他层的关系 |
|---|---|---|
| `@Scheduled` | Job 类 | 按 `initialDelay/fixedDelay` 等配置周期执行后台归并/回填等任务；由调度线程执行，不经过 HTTP Controller。它要求启动类或配置打开 `@EnableScheduling`。 |
| `@PostConstruct` | 任务服务 | 依赖注入完成后、对外服务前执行一次：恢复中断/待处理任务并启动执行线程池。它发生在请求之前，不是请求入口。 |
| `@PreDestroy` | 任务服务 | 容器销毁 Bean 前关闭线程池、释放资源；和 `@PostConstruct` 成对，避免进程退出后仍有后台线程写库。 |

### 3.7 测试

| 注解 | 主要出现位置 | 为什么用、和其他层的关系 |
|---|---|---|
| `@Test` | `src/test/java` 下的测试方法 | JUnit 5 测试入口；测试不是生产 Bean，不注册到 Spring 容器。 |
| `@DisplayName` | 测试方法/类 | 测试报告中的可读名称，方便失败时定位场景；不改变测试逻辑。 |
| `@ExtendWith` | `MaterialOrganizeServiceTest` 等 | 加载 MockitoExtension，管理 `@Mock` 的初始化和生命周期；不启动 Spring 容器。 |
| `@Mock` | 服务单测字段 | 用测试替身替代 Mapper、Feign 客户端或下游 Service，隔离真实数据库/网络，只验证当前类的分支和调用契约。 |
| `@AfterEach` | 测试类 | 每个用例后清理 `UserContext` 这个 ThreadLocal，避免线程复用时用例相互污染。 |

## 4. 容易混淆或容易被“架构口号”写错的地方

### 4.1 同一个 HTTP 注解在 Controller 和 Feign 上语义不同

`@GetMapping`、`@PostMapping`、`@RequestParam` 等在 Controller 上是**入站映射**，在 `@FeignClient` 接口上是**出站契约声明**。Feign 复用 Spring MVC 的注解体系，但调用方向相反：前者由 Spring MVC 把浏览器/上游请求交给方法，后者由 Feign 把方法调用编码成发往目标服务的 HTTP 请求。源码注释按文件位置区分了这两种含义。

### 4.2 Controller 不总是“只调用 Service”

`MaterialController.splitToc` 在调用拆章 Service 后，直接通过本服务的 `MaterialMapper` 读取资料，再启动知识点任务。这是当前服务内部的编排例外，不跨 schema，也不访问其他服务的数据。`MaterialController` 的下载接口还直接返回 `ResponseEntity<Resource>` 文件流，而不是统一 Result。因此注释只写“数据访问限于本服务”，不写不真实的“Controller 从不访问 Mapper/永远返回 Result”。

### 4.3 `@Valid` 不是“有校验注解就自动生效”

DTO 字段上的 `@NotBlank`、`@Size` 等约束只有在 Controller 参数上标了 `@Valid`（或等价触发方式）时，才在这条请求上被 Spring 执行。没有 `@Valid` 的入口可能有自己的校验，或由 Service 承担检查。阅读 `@RequestBody` 的注释时，要看它是否同时标了 `@Valid`。

### 4.4 `@Transactional` 属于 Service 代理，不属于路由

事务由 Spring 为 Service 方法创建代理来管理。Controller 只负责把请求转换成业务调用；远程 Feign 调用也不因为经过 Service 就自动进入数据库事务。把事务边界放在 Service 才能保证多个写表的操作作为一个业务单元提交/回滚，同时避免 HTTP 或 RPC 的长事务。

### 4.5 内部调用不经过用户 Gateway

Gateway 的默认过滤器会给**它转发**的请求追加 `X-Internal-Token`；但 Feign 客户端直接按服务名调用目标服务，不经过 Gateway。共享 common 的 `InternalAuthAutoConfiguration` 在 `app.internal.enabled=true` 时装配内部令牌校验 Filter（服务端）和 Feign `RequestInterceptor`（客户端）；各服务配置又显式设置了内部开关和令牌。内部接口路径不在 Gateway 路由表中，不能仅靠“浏览器访问不到”做安全，仍需内部令牌。

### 4.6 身份头从 Gateway 和 Feign 进入，业务不重复解析 JWT

Gateway 的 `AuthFilter` 验签后会写 `X-User-Id`/`X-User-Role`，并在验签前清掉伪造的 `X-User-*` 头；内容模式写 `X-Content-Owner-Id` 并做目标用户检查。服务间调用则通过 Feign 的 `@RequestHeader` 显式携带用户 id。业务代码通过 `UserContext` 取当前用户，不重复解析 token；这个边界是数据隔离的基础。

### 4.7 注解不是文档的同义词

`@Tag`、`@Operation` 只影响 OpenAPI 输出；`@Override` 只影响编译检查；`@Data`/`@Slf4j` 主要影响编译期生成；测试注解主要影响测试生命周期。这些注解和请求鉴权、数据库访问没有直接因果关系，不能看到它们就推断系统行为。

### 4.8 用全限定名不是重复定义

源码里有 2 个注解使用了全限定名写法：

- `@org.springframework.format.annotation.DateTimeFormat`
- `@org.springframework.web.bind.annotation.RequestParam`

它们和短名注解是同一类型；注释按实际源码中的写法标注，避免在阅读时误以为是另一个注解，也避免和同名类混淆。

## 5. 维护约定

1. 新增/改动注解时，在注解所在行上方补 `// [注解] @名称：用途；为什么在这里；和哪一层/哪条调用链有关`。一行多个注解时逐个说明。
2. 内联在方法参数上的注解，说明放在方法声明或参数所在行的上方；`@Param` 等循环参数如果逐个出现，就逐个保持可查。
3. 注释必须描述真实实现。发现“设计上应该如此、代码实际不同”的情况，写明当前例外（例如上面的 `MaterialController`），不要把规则写成事实。
4. 文档级关系放在本文，单点原因放在代码旁；避免一条注释只写“这是 xxx 注解”而不说明作用。
5. 改动完成后运行后端全量测试；只加注释也不能跳过编译和测试，以确认没有因为插入位置影响语法或注解绑定。
