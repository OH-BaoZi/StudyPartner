<script setup>
import { onLaunch } from '@dcloudio/uni-app'

onLaunch(() => {
  // 冷启动：不做强制跳转，交给各页面自己判断登录态，避免启动白屏闪烁
  console.log('[伴学助手] App Launch')
})
</script>

<style lang="scss">
/* ============ 全局设计令牌（一屏一个价值，克制用色） ============ */
page {
  --color-primary: #2b6de5;
  --color-success: #22a06b;
  --color-danger: #e5484d;
  --color-warning: #f5a524;

  --color-text: #1f2329;
  --color-text-sub: #646a73;
  --color-text-weak: #8a8f99;

  --color-bg: #f5f7fa;
  --color-card: #ffffff;
  --color-border: #e5e6eb;

  background-color: var(--color-bg);
  color: var(--color-text);
  font-size: 28rpx;
  font-family: -apple-system, BlinkMacSystemFont, 'Helvetica Neue', 'PingFang SC',
    'Microsoft YaHei', sans-serif;
}

/* ============ 通用工具类 ============ */
.page-wrap {
  min-height: 100vh;
  padding: 24rpx;
  box-sizing: border-box;
}

.card {
  background: var(--color-card);
  border-radius: 20rpx;
  padding: 32rpx;
  margin-bottom: 24rpx;
  box-shadow: 0 2rpx 12rpx rgba(31, 35, 41, 0.04);
}

.card-title {
  font-size: 32rpx;
  font-weight: 600;
  margin-bottom: 20rpx;
}

.text-sub {
  color: var(--color-text-sub);
  font-size: 26rpx;
}

.text-weak {
  color: var(--color-text-weak);
  font-size: 24rpx;
}

/* ============ 空态（体验感：每个空场景都要有引导） ============ */
.empty-state {
  padding: 100rpx 40rpx;
  text-align: center;
  color: var(--color-text-weak);

  .empty-title {
    font-size: 30rpx;
    color: var(--color-text-sub);
    margin-bottom: 16rpx;
  }

  .empty-desc {
    font-size: 26rpx;
    line-height: 1.6;
    margin-bottom: 40rpx;
  }
}

/* ============ 加载态（AI 等待必须有过程感，不能白屏干等） ============ */
.loading-box {
  padding: 80rpx 40rpx;
  text-align: center;
  color: var(--color-text-sub);
  font-size: 26rpx;
}

/* ============ 按钮 ============ */
.btn-primary {
  background: var(--color-primary);
  color: #fff;
  border-radius: 16rpx;
  height: 88rpx;
  line-height: 88rpx;
  text-align: center;
  font-size: 30rpx;
  font-weight: 500;

  &.is-plain {
    background: transparent;
    color: var(--color-primary);
    border: 2rpx solid var(--color-primary);
    line-height: 84rpx;
  }

  &.is-disabled {
    opacity: 0.5;
  }
}

/* AI 生成内容免责声明（审核需要，每个 AI 输出位置都要带） */
.ai-disclaimer {
  font-size: 22rpx;
  color: var(--color-text-weak);
  line-height: 1.5;
  margin-top: 16rpx;
}
</style>
