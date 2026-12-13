### 本次更新内容

- **修复闹钟精准权限授予后状态未立即刷新的问题**：
  - 在闹钟页面监听 `ON_RESUME` 与系统 `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` 广播，从系统设置授权返回后立即隐藏权限提示条、自动用精准通道重新调度所有已开启闹钟并弹出成功提示。

















