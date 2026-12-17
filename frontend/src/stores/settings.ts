import { defineStore } from 'pinia';
import { computed, reactive, ref, watch } from 'vue';

export type ThemeMode = 'dark' | 'light' | 'system';
export type AccentColor = 'indigo' | 'sky' | 'emerald' | 'amber' | 'rose';
export type FontDensity = 'compact' | 'default' | 'comfortable';

export interface AppSettings {
  themeMode: ThemeMode;
  accent: AccentColor;
  fontSize: FontDensity;
  defaultPeekLimit: number;
  liveBufferSize: number;
  autoPrettyJson: boolean;
  confirmProdOps: boolean;
}

const STORAGE_KEY = 'mq-desktop-settings-v1';

const DEFAULT_SETTINGS: AppSettings = {
  themeMode: 'light',
  accent: 'indigo',
  fontSize: 'default',
  defaultPeekLimit: 50,
  liveBufferSize: 500,
  autoPrettyJson: true,
  confirmProdOps: true
};

export const ACCENT_PRESETS: Array<{ id: AccentColor; label: string; hex: string }> = [
  { id: 'indigo', label: '靛蓝', hex: '#6366f1' },
  { id: 'sky', label: '天蓝', hex: '#0ea5e9' },
  { id: 'emerald', label: '翠绿', hex: '#10b981' },
  { id: 'amber', label: '琥珀', hex: '#f59e0b' },
  { id: 'rose', label: '玫红', hex: '#f43f5e' }
];

export const useSettingsStore = defineStore('settings', () => {
  const state = reactive<AppSettings>({ ...DEFAULT_SETTINGS });
  const systemPrefersDark = ref(true);
  let initialized = false;

  const resolvedTheme = computed<'dark' | 'light'>(() => {
    if (state.themeMode === 'system') {
      return systemPrefersDark.value ? 'dark' : 'light';
    }
    return state.themeMode;
  });

  function load() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (raw) {
        Object.assign(state, DEFAULT_SETTINGS, JSON.parse(raw));
      }
    } catch {
      // ignore invalid stored settings
    }
  }

  function persist() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch {
      // ignore storage errors
    }
  }

  function applyToDocument() {
    const root = document.documentElement;
    const isDark = resolvedTheme.value === 'dark';
    root.classList.toggle('dark', isDark);
    root.classList.toggle('light', !isDark);
    root.setAttribute('data-accent', state.accent);
    root.setAttribute('data-density', state.fontSize);
  }

  function init() {
    if (initialized) return;
    initialized = true;
    load();

    if (typeof window !== 'undefined' && window.matchMedia) {
      const mq = window.matchMedia('(prefers-color-scheme: dark)');
      systemPrefersDark.value = mq.matches;
      mq.addEventListener('change', (e) => {
        systemPrefersDark.value = e.matches;
      });
    }

    watch(
      () => ({ ...state, resolved: resolvedTheme.value }),
      () => {
        applyToDocument();
        persist();
      },
      { deep: true, immediate: true }
    );
  }

  function toggleQuickTheme() {
    state.themeMode = resolvedTheme.value === 'dark' ? 'light' : 'dark';
  }

  function resetDefaults() {
    Object.assign(state, DEFAULT_SETTINGS);
  }

  return {
    state,
    resolvedTheme,
    init,
    toggleQuickTheme,
    resetDefaults
  };
});
