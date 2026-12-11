<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useThemeStore, THEMES } from './stores/theme';
import { tokenStore } from './stores/auth';

const route = useRoute();
const router = useRouter();
const theme = useThemeStore();
const toastText = ref('');
let toastTimer: ReturnType<typeof setTimeout> | null = null;

const navGroups = [
    {
        label: '工作空间',
        items: [
            { path: '/dashboard', label: '工作台', glyph: '▦' },
            { path: '/knowledge', label: '知识库', glyph: '▤', badge: '6' },
            { path: '/documents', label: '文档管理', glyph: '▧' },
            { path: '/chat', label: '智能问答', glyph: '◉' },
        ],
    },
    {
        label: '系统',
        items: [
            { path: '/model', label: '模型与配置', glyph: '⚙' },
            { path: '/admin', label: '管理后台', glyph: '◈' },
        ],
    },
];

const currentTitle = computed(() => (route.meta.title as string) ?? '工作台');

async function logout(): Promise<void> {
  tokenStore.clear();
  await router.push('/login');
}

function showToast(message: string): void {
    toastText.value = message;
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { toastText.value = ''; }, 2400);
}
</script>

<template>
  <div class="app">
    <aside class="sidebar">
      <div class="brand">
        <span class="logo">◈</span>
        <span>知库 <span style="font-size:10px;font-weight:500;color:#8b93a7">AI</span></span>
      </div>
      <template v-for="group in navGroups" :key="group.label">
        <div class="nav-label">{{ group.label }}</div>
        <nav class="nav">
          <router-link
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            :class="{ active: route.path === item.path }"
          >
            <span>{{ item.glyph }}</span>{{ item.label }}
            <span v-if="item.badge" class="badge">{{ item.badge }}</span>
          </router-link>
        </nav>
      </template>
      <div class="sidebar-foot">
        <div class="user-mini">
          <div class="avatar">陈</div>
          <div>
            <div style="color:#fff;font-weight:600">已登录用户</div>
            <button class="logout" style="background:none;border:0;color:var(--txt-3);cursor:pointer;padding:0;font-size:11px" @click="logout">退出登录</button>
          </div>
        </div>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <div class="crumb">工作空间 / <b>{{ currentTitle }}</b></div>
        <div class="spacer"></div>
        <div class="theme-switch" role="group" aria-label="主题切换">
          <button
            v-for="t in THEMES"
            :key="t.key"
            :class="{ on: theme.current === t.key }"
            @click="theme.apply(t.key)"
          >{{ t.label }}</button>
        </div>
      </header>
      <div class="content">
        <router-view @toast="showToast" />
      </div>
    </div>
  </div>
  <div class="toast" :class="{ on: !!toastText }">{{ toastText }}</div>
</template>
