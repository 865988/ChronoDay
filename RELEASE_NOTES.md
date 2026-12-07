### 本次更新内容

- **修复多进程启动偶发闪退（WorkManager 未初始化异常）**：
  - 修复百度定位 `:remote` 独立子进程触发 `ChronoDayApplication.onCreate()` 时重复访问 `DataStore` 与 `WorkManager` 导致的 `IllegalStateException: WorkManager is not initialized properly` 崩溃；
  - 仅在主进程执行数据库与后台任务调度初始化，并实现 `Configuration.Provider` 按需初始化兜底。




