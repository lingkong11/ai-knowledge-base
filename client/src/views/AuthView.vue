<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { login, register } from '../api/client';
import { tokenStore } from '../stores/auth';

const emit = defineEmits<{ toast: [message: string] }>();
const route = useRoute();
const router = useRouter();

const mode = computed(() => route.name === 'register' ? 'register' : 'login');
const username = ref('');
const password = ref('');
const error = ref('');
const busy = ref(false);

async function submit(): Promise<void> {
  if (busy.value) return;
  error.value = '';
  busy.value = true;
  try {
    const response = mode.value === 'register'
      ? await register(username.value, password.value)
      : await login(username.value, password.value);
    tokenStore.set(response.token);
    emit('toast', mode.value === 'register' ? '注册成功，已自动登录' : '登录成功');
    await router.push('/dashboard');
  } catch (e) {
    error.value = e instanceof Error ? e.message : '请求失败';
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <section class="auth-wrap">
    <div class="card auth-card">
      <h1>{{ mode === 'register' ? '注册账号' : '登录知库' }}</h1>
      <p class="auth-sub">{{ mode === 'register' ? '注册后自动创建独立租户' : '使用用户名与口令继续' }}</p>
      <form @submit.prevent="submit">
        <label class="auth-label">用户名
          <input v-model="username" class="auth-input" autocomplete="username" placeholder="3-32 位字母数字或下划线" />
        </label>
        <label class="auth-label">口令
          <input v-model="password" class="auth-input" type="password" autocomplete="current-password" placeholder="至少 8 位" />
        </label>
        <p v-if="error" class="auth-error">{{ error }}</p>
        <button class="btn primary auth-submit" type="submit" :disabled="busy">
          {{ busy ? '请稍候…' : (mode === 'register' ? '注册并登录' : '登录') }}
        </button>
      </form>
      <p class="auth-switch">
        {{ mode === 'register' ? '已有账号？' : '还没有账号？' }}
        <router-link :to="mode === 'register' ? '/login' : '/register'">
          {{ mode === 'register' ? '去登录' : '注册新租户' }}
        </router-link>
      </p>
    </div>
  </section>
</template>

<style scoped>
.auth-wrap { display: flex; justify-content: center; padding-top: 8vh; }
.auth-card { width: 380px; padding: 28px; }
.auth-card h1 { margin: 0 0 6px; font-size: 22px; }
.auth-sub { color: var(--txt-3); font-size: 13px; margin: 0 0 20px; }
.auth-label { display: block; font-size: 13px; margin-bottom: 14px; color: var(--txt-2); }
.auth-input { display: block; width: 100%; margin-top: 6px; padding: 10px 12px; border: 1px solid var(--line); border-radius: 8px; background: var(--panel-2); color: var(--txt); font: inherit; }
.auth-error { color: var(--err); font-size: 12px; margin: -4px 0 12px; }
.auth-submit { width: 100%; }
.auth-switch { margin: 18px 0 0; font-size: 13px; color: var(--txt-3); text-align: center; }
.auth-switch a { color: var(--accent); }
</style>
