<template>
  <div ref="editorRoot" class="rounded-lg border border-slate-700/70 bg-slate-950 overflow-hidden text-xs"></div>
</template>

<script setup lang="ts">
import { onMounted, onBeforeUnmount, ref, watch } from 'vue';
import { Compartment, EditorState } from '@codemirror/state';
import { EditorView, keymap } from '@codemirror/view';
import { defaultKeymap } from '@codemirror/commands';
import { json } from '@codemirror/lang-json';
import { oneDark } from '@codemirror/theme-one-dark';
import { useSettingsStore } from '@/stores/settings';

const props = withDefaults(
  defineProps<{
    modelValue: string;
    readonly?: boolean;
    minHeight?: string;
  }>(),
  {
    readonly: false,
    minHeight: '150px'
  }
);

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void;
}>();

const settings = useSettingsStore();
const editorRoot = ref<HTMLElement | null>(null);
const themeCompartment = new Compartment();
let view: EditorView | null = null;
let internalUpdate = false;

const lightTheme = EditorView.theme(
  {
    '&': { backgroundColor: '#ffffff', color: '#0f172a' },
    '.cm-gutters': { backgroundColor: '#f8fafc', color: '#64748b', borderRight: '1px solid #e2e8f0' },
    '.cm-activeLine': { backgroundColor: '#f1f5f9' },
    '.cm-cursor': { borderLeftColor: '#0f172a' }
  },
  { dark: false }
);

function getThemeExtension() {
  return settings.resolvedTheme === 'dark' ? oneDark : lightTheme;
}

onMounted(() => {
  if (!editorRoot.value) return;
  const state = EditorState.create({
    doc: props.modelValue,
    extensions: [
      keymap.of(defaultKeymap),
      json(),
      themeCompartment.of(getThemeExtension()),
      EditorState.readOnly.of(props.readonly),
      EditorView.lineWrapping,
      EditorView.theme({
        '&': { minHeight: props.minHeight, maxHeight: '320px', fontSize: '12px' },
        '.cm-scroller': { overflow: 'auto', fontFamily: 'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace' }
      }),
      EditorView.updateListener.of((update) => {
        if (update.docChanged) {
          internalUpdate = true;
          emit('update:modelValue', update.state.doc.toString());
          internalUpdate = false;
        }
      })
    ]
  });
  view = new EditorView({ state, parent: editorRoot.value });
});

watch(
  () => settings.resolvedTheme,
  () => {
    if (!view) return;
    view.dispatch({
      effects: themeCompartment.reconfigure(getThemeExtension())
    });
  }
);

watch(
  () => props.modelValue,
  (val) => {
    if (internalUpdate || !view) return;
    const current = view.state.doc.toString();
    if (val !== current) {
      view.dispatch({
        changes: { from: 0, to: current.length, insert: val || '' }
      });
    }
  }
);

onBeforeUnmount(() => {
  view?.destroy();
});
</script>
