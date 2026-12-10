import { defineStore } from 'pinia';
import { ref, watch } from 'vue';

export type ThemeKey = 'obsidian' | 'lumen' | 'indigo';

export const THEMES: Array<{ key: ThemeKey; label: string }> = [
    { key: 'obsidian', label: 'A 曜石玻璃' },
    { key: 'lumen', label: 'B 智识浅岩' },
    { key: 'indigo', label: 'C 靛蓝秩序' },
];

const STORAGE_KEY = 'kb.theme';

function initialTheme(): ThemeKey {
    try {
        const saved = localStorage.getItem(STORAGE_KEY);
        if (saved === 'obsidian' || saved === 'indigo' || saved === 'lumen') {
            return saved;
        }
    } catch {
        // localStorage 不可用时回退默认主题
    }
    return 'lumen';
}

/** 主题状态：切换即时写入 documentElement 并持久化，刷新保持。 */
export const useThemeStore = defineStore('theme', () => {
    const current = ref<ThemeKey>(initialTheme());

    function apply(key: ThemeKey): void {
        current.value = key;
        const root = document.documentElement;
        if (key === 'lumen') {
            root.removeAttribute('data-theme');
        } else {
            root.setAttribute('data-theme', key);
        }
    }

    watch(current, key => {
        try {
            localStorage.setItem(STORAGE_KEY, key);
        } catch {
            // 忽略持久化失败，主题在当前会话仍生效
        }
    });

    apply(current.value);

    return { current, apply };
});
