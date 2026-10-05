<template>
  <el-container class="layout">
    <!-- 顶部导航栏 - 极简白色细条 -->
    <el-header class="navbar">
      <div class="navbar-inner">
        <!-- Logo - 黑色粗体紧字距 -->
        <div class="logo" @click="$router.push('/')">
          <span class="logo-text">包你学会</span>
          <span class="logo-dot">·</span>
          <span class="logo-sub">智能学伴</span>
        </div>

        <!-- 导航菜单 - 深色醒目大字号链接 -->
        <nav class="nav-menu">
          <router-link to="/" class="nav-link" :class="{ 'is-home': true }">首页</router-link>
          <router-link to="/diagnosis" class="nav-link">学情诊断</router-link>
          <router-link to="/chat" class="nav-link">AI 对话</router-link>
          <router-link to="/plan/overview" class="nav-link">学习计划</router-link>
          <router-link to="/learning/tasks" class="nav-link">学习中心</router-link>
          <router-link to="/learning/wrong-questions" class="nav-link">错题本</router-link>
          <router-link to="/knowledge-graph" class="nav-link">知识图谱</router-link>
          <router-link to="/learning/report" class="nav-link">学习报告</router-link>
          <router-link to="/group" class="nav-link">学习小组</router-link>
          <router-link to="/points" class="nav-link">积分</router-link>
        </nav>

        <!-- 右侧操作区 -->
        <div class="nav-right">
          <template v-if="userStore.isLoggedIn">
            <el-dropdown @command="handleCommand">
              <span class="user-info">
                <span class="user-avatar">{{ userStore.getNickname.charAt(0) }}</span>
                <span class="username">{{ userStore.getNickname }}</span>
                <el-icon><ArrowDown /></el-icon>
              </span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="profile">
                    <el-icon><User /></el-icon> 个人中心
                  </el-dropdown-item>
                  <el-dropdown-item command="logout" divided>
                    <el-icon><SwitchButton /></el-icon> 退出登录
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <a class="nav-link" @click="openLogin">登录</a>
            <a class="nav-link" @click="openRegister">注册</a>
          </template>
        </div>
      </div>
    </el-header>

    <!-- 主内容区 -->
    <el-main class="main-content">
      <router-view />
    </el-main>

    <!-- 底部 - 极简白底黑字 -->
    <el-footer class="footer">
      <div class="footer-inner">
        <div class="footer-brand">
          <span class="footer-logo">包你学会 · 智能学伴</span>
        </div>
        <p>让每个学生都能真正学会英语 — 2026</p>
      </div>
    </el-footer>
  </el-container>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useStudentStore } from '@/stores/modules/student'
import { useAuth } from '@/composables/useAuth'
import { ArrowDown, User, SwitchButton } from '@element-plus/icons-vue'

const router = useRouter()
const userStore = useStudentStore()
const { openLogin, openRegister } = useAuth()

const handleCommand = (command) => {
  if (command === 'profile') {
    router.push('/profile')
  } else if (command === 'logout') {
    userStore.logout()
    router.push('/')
  }
}
</script>

<style scoped lang="scss">
.layout {
  min-height: 100vh;
  background: var(--bg-page);
}

/* 导航栏 - 极简白色细条 sticky */
.navbar {
  background: var(--bg-page);
  border-bottom: 1px solid var(--border-light);
  height: 56px !important;
  position: sticky;
  top: 0;
  z-index: 100;
}

.navbar-inner {
  max-width: 1200px;
  margin: 0 auto;
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}

/* Logo - 黑色粗体紧字距 */
.logo {
  cursor: pointer;
  display: flex;
  align-items: baseline;
  gap: 6px;
  transition: var(--transition);

  &:hover {
    opacity: 0.6;
  }

  .logo-text {
    font-size: 16px;
    font-weight: var(--fw-heavy);
    letter-spacing: var(--tracking-tight);
    color: var(--text-1);
  }

  .logo-dot {
    color: var(--text-3);
    font-size: 14px;
  }

  .logo-sub {
    font-size: 12px;
    color: var(--text-3);
    letter-spacing: var(--tracking-tight);
  }
}

/* 导航菜单 - 深色醒目大字号链接 */
.nav-menu {
  display: flex;
  gap: 36px;
}

.nav-link {
  font-size: 15px;
  font-weight: var(--fw-medium);
  color: var(--text-1);
  text-decoration: none;
  cursor: pointer;
  transition: var(--transition-fast);
  letter-spacing: var(--tracking-tight);
  padding: 4px 0;
  position: relative;

  &:hover {
    color: var(--text-1);
    text-decoration: none;

    &::after {
      transform: scaleX(1);
    }
  }

  &::after {
    content: '';
    position: absolute;
    left: 0;
    bottom: -2px;
    width: 100%;
    height: 1.5px;
    background: var(--text-1);
    transform: scaleX(0);
    transform-origin: left;
    transition: transform 0.25s ease;
  }

  /* 首页链接: 仅精确匹配时才激活,避免 /diagnosis 等子路径也激活首页 */
  &.is-home {
    &.router-link-active:not(.router-link-exact-active) {
      color: var(--text-1);
      font-weight: var(--fw-medium);

      &::after {
        transform: scaleX(0);
      }
    }

    &.router-link-exact-active {
      color: var(--text-1);
      font-weight: var(--fw-bold);

      &::after {
        transform: scaleX(1);
      }
    }
  }

  /* 其他链接: 包含匹配 (例如 /plan/detail 也会激活 "学习计划") */
  &:not(.is-home) {
    &.router-link-active {
      color: var(--text-1);
      font-weight: var(--fw-bold);

      &::after {
        transform: scaleX(1);
      }
    }
  }
}

.nav-right {
  display: flex;
  align-items: center;
  gap: 20px;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  outline: none;
  padding: 4px 8px;
  transition: var(--transition-fast);

  &:hover {
    background: var(--bg-hover);
  }

  .username {
    font-size: 14px;
    color: var(--text-1);
    font-weight: var(--fw-medium);
  }
}

/* 头像 - 方形极简 */
.user-avatar {
  width: 24px;
  height: 24px;
  background: var(--text-1);
  color: #fff;
  font-size: 11px;
  font-weight: var(--fw-bold);
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--radius-sm);
}

.main-content {
  min-height: calc(100vh - 56px - 80px);
  padding: 0;
  background: var(--bg-page);
}

/* 底部 - 极简白底黑字 */
.footer {
  background: var(--bg-page);
  color: var(--text-3);
  text-align: center;
  height: 80px !important;
  display: flex;
  align-items: center;
  justify-content: center;
  border-top: 1px solid var(--border-light);

  .footer-inner {
    text-align: center;
  }

  .footer-brand {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 8px;
    margin-bottom: 8px;
    font-size: var(--fs-small);
    color: var(--text-1);
    font-weight: var(--fw-bold);
    letter-spacing: var(--tracking-tight);
  }

  .footer-logo {
    color: var(--text-1);
  }

  p {
    margin: 0;
    font-size: var(--fs-link);
    color: var(--text-3);
  }
}
</style>
