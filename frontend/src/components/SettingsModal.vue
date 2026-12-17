<template>
  <div class="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
    <div class="w-full max-w-lg rounded-xl bg-slate-900 border border-slate-700/80 shadow-2xl overflow-hidden text-xs">
      <div class="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
        <div class="flex items-center gap-2">
          <Settings class="w-4 h-4 text-indigo-400" />
          <h3 class="text-sm font-semibold text-slate-100">桌面端设置</h3>
        </div>
        <button @click="$emit('close')" class="text-slate-400 hover:text-slate-200">
          <X class="w-4 h-4" />
        </button>
      </div>

      <div class="p-5 space-y-5 max-h-[75vh] overflow-y-auto">
        <!-- 外观与主题 -->
        <div class="space-y-3">
          <div class="text-[11px] font-semibold uppercase tracking-wider text-slate-400">外观与主题</div>

          <div>
            <label class="block text-slate-300 mb-2">主题模式</label>
            <div class="grid grid-cols-3 gap-2">
              <button
                v-for="mode in themeModes"
                :key="mode.id"
                type="button"
                @click="settings.state.themeMode = mode.id"
                class="flex items-center justify-center gap-2 py-2 px-3 rounded-lg border transition font-medium"
                :class="
                  settings.state.themeMode === mode.id
                    ? 'border-indigo-500 bg-indigo-950/40 text-indigo-300'
                    : 'border-slate-800 bg-slate-950/60 text-slate-400 hover:text-slate-200'
                "
              >
                <component :is="mode.icon" class="w-3.5 h-3.5" />
                {{ mode.label }}
              </button>
            </div>
          </div>

          <div>
            <label class="block text-slate-300 mb-2">强调色</label>
            <div class="flex items-center gap-2.5">
              <button
                v-for="preset in ACCENT_PRESETS"
                :key="preset.id"
                type="button"
                @click="settings.state.accent = preset.id"
                class="flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg border transition"
                :class="
                  settings.state.accent === preset.id
                    ? 'border-indigo-500 bg-indigo-950/40 text-slate-100'
                    : 'border-slate-800 bg-slate-950/60 text-slate-400 hover:text-slate-200'
                "
              >
                <span class="w-3 h-3 rounded-full" :style="{ backgroundColor: preset.hex }"></span>
                <span>{{ preset.label }}</span>
              </button>
            </div>
          </div>

          <div>
            <label class="block text-slate-300 mb-2">界面字号密度</label>
            <div class="grid grid-cols-3 gap-2">
              <button
                v-for="d in densities"
                :key="d.id"
                type="button"
                @click="settings.state.fontSize = d.id"
                class="py-1.5 px-3 rounded-lg border transition"
                :class="
                  settings.state.fontSize === d.id
                    ? 'border-indigo-500 bg-indigo-950/40 text-indigo-300'
                    : 'border-slate-800 bg-slate-950/60 text-slate-400 hover:text-slate-200'
                "
              >
                {{ d.label }}
              </button>
            </div>
          </div>
        </div>

        <!-- 消息与操作偏好 -->
        <div class="space-y-3 pt-3 border-t border-slate-800">
          <div class="text-[11px] font-semibold uppercase tracking-wider text-slate-400">消息与工作台偏好</div>

          <div class="grid grid-cols-2 gap-3">
            <div>
              <label class="block text-slate-300 mb-1">默认窥视 (Peek) 条数</label>
              <select v-model.number="settings.state.defaultPeekLimit" class="input-field">
                <option :value="20">20 条</option>
                <option :value="50">50 条</option>
                <option :value="100">100 条</option>
                <option :value="200">200 条</option>
              </select>
            </div>
            <div>
              <label class="block text-slate-300 mb-1">实时监听内存缓存上限</label>
              <select v-model.number="settings.state.liveBufferSize" class="input-field">
                <option :value="200">200 条</option>
                <option :value="500">500 条</option>
                <option :value="1000">1000 条</option>
                <option :value="2000">2000 条</option>
              </select>
            </div>
          </div>

          <label class="flex items-center justify-between p-2.5 rounded-lg border border-slate-800 bg-slate-950/50 cursor-pointer">
            <div>
              <div class="text-slate-200 font-medium">详情自动格式化 JSON</div>
              <div class="text-[11px] text-slate-500">查看消息详情时默认以美化缩进展示 JSON</div>
            </div>
            <input v-model="settings.state.autoPrettyJson" type="checkbox" class="rounded bg-slate-900 border-slate-700" />
          </label>

          <label class="flex items-center justify-between p-2.5 rounded-lg border border-slate-800 bg-slate-950/50 cursor-pointer">
            <div>
              <div class="text-slate-200 font-medium">高危运维操作二次确认</div>
              <div class="text-[11px] text-slate-500">清空队列、删除资源前弹出确认提示</div>
            </div>
            <input v-model="settings.state.confirmProdOps" type="checkbox" class="rounded bg-slate-900 border-slate-700" />
          </label>
        </div>
      </div>

      <div class="px-5 py-3 border-t border-slate-800 flex items-center justify-between bg-slate-950/50">
        <button
          @click="settings.resetDefaults()"
          class="px-3 py-1.5 rounded text-slate-400 hover:text-slate-200 hover:bg-slate-800"
        >
          恢复默认
        </button>
        <button
          @click="$emit('close')"
          class="px-4 py-1.5 rounded-md bg-indigo-600 hover:bg-indigo-500 text-white font-medium"
        >
          完成
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { Monitor, Moon, Settings, Sun, X } from 'lucide-vue-next';
import { ACCENT_PRESETS, useSettingsStore, type FontDensity, type ThemeMode } from '@/stores/settings';

defineEmits<{
  (e: 'close'): void;
}>();

const settings = useSettingsStore();

const themeModes: Array<{ id: ThemeMode; label: string; icon: any }> = [
  { id: 'dark', label: '深色', icon: Moon },
  { id: 'light', label: '浅色', icon: Sun },
  { id: 'system', label: '跟随系统', icon: Monitor }
];

const densities: Array<{ id: FontDensity; label: string }> = [
  { id: 'compact', label: '紧凑 (14px)' },
  { id: 'default', label: '标准 (16px)' },
  { id: 'comfortable', label: '宽松 (17px)' }
];
</script>

<style scoped>
@reference "../style.css";
.input-field {
  @apply w-full px-2.5 py-1.5 rounded-md bg-slate-950 border border-slate-800 text-xs text-slate-100 focus:outline-none focus:border-indigo-500;
}
</style>
