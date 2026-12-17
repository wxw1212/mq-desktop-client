<template>
  <div class="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
    <div class="w-full max-w-2xl rounded-xl bg-slate-900 border border-slate-700/80 shadow-2xl overflow-hidden flex flex-col max-h-[90vh]">
      <div class="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
        <h3 class="text-sm font-semibold text-slate-100">
          {{ editing ? '编辑 MQ 连接' : '新建 MQ 连接' }}
        </h3>
        <button @click="$emit('close')" class="text-slate-400 hover:text-slate-200">
          <X class="w-4 h-4" />
        </button>
      </div>

      <div class="p-5 overflow-y-auto space-y-4 text-xs">
        <!-- MQ 类型选择 -->
        <div>
          <label class="block text-slate-400 mb-2 font-medium">消息队列类型</label>
          <div class="grid grid-cols-3 gap-2">
            <button
              v-for="meta in Object.values(MQ_META)"
              :key="meta.type"
              type="button"
              @click="selectType(meta.type)"
              class="p-2.5 rounded-lg border text-left transition"
              :class="
                form.type === meta.type
                  ? 'border-indigo-500 bg-indigo-950/40'
                  : 'border-slate-800 bg-slate-950/60 hover:border-slate-700'
              "
            >
              <div class="flex items-center justify-between">
                <span class="font-semibold text-slate-100">{{ meta.label }}</span>
                <span class="px-1.5 py-0.5 rounded text-[10px] border" :class="meta.badgeClass">{{ meta.shortLabel }}</span>
              </div>
              <p class="text-[10px] text-slate-500 mt-1 truncate">{{ meta.description }}</p>
            </button>
          </div>
        </div>

        <!-- 基础配置 -->
        <div class="grid grid-cols-3 gap-3">
          <div class="col-span-1">
            <label class="block text-slate-400 mb-1">连接名称 *</label>
            <input v-model="form.name" type="text" placeholder="如：本地测试 RabbitMQ" class="input-field" />
          </div>
          <div>
            <label class="block text-slate-400 mb-1">分组</label>
            <input v-model="form.groupName" type="text" placeholder="默认分组" class="input-field" />
          </div>
          <div>
            <label class="block text-slate-400 mb-1">环境标签</label>
            <select v-model="form.env" class="input-field">
              <option value="dev">DEV（开发）</option>
              <option value="test">TEST（测试）</option>
              <option value="staging">STAGING（预发）</option>
              <option value="prod">PROD（生产）</option>
            </select>
          </div>
        </div>

        <!-- 主机与端口 -->
        <div class="grid grid-cols-3 gap-3">
          <div class="col-span-2">
            <label class="block text-slate-400 mb-1">主机地址 (Host)</label>
            <input v-model="form.host" type="text" placeholder="127.0.0.1" class="input-field font-mono" />
          </div>
          <div>
            <label class="block text-slate-400 mb-1">端口 (Port)</label>
            <input v-model.number="form.port" type="number" class="input-field font-mono" />
          </div>
        </div>

        <!-- 认证信息 -->
        <div class="grid grid-cols-2 gap-3">
          <div>
            <label class="block text-slate-400 mb-1">
              {{ form.type === 'ROCKETMQ' ? '用户名 / AccessKey' : '用户名 (Username)' }}
            </label>
            <input v-model="form.username" type="text" placeholder="可选" class="input-field" />
          </div>
          <div>
            <label class="block text-slate-400 mb-1">
              {{ form.type === 'ROCKETMQ' ? '密码 / SecretKey' : '密码 (Password)' }}
            </label>
            <input v-model="form.password" type="password" placeholder="可选" class="input-field" />
          </div>
        </div>

        <!-- 协议专属配置 -->
        <div class="rounded-lg border border-slate-800 bg-slate-950/50 p-3.5 space-y-3">
          <div class="text-[11px] font-semibold text-slate-300">{{ MQ_META[form.type].label }} 专属参数</div>

          <template v-if="form.type === 'RABBITMQ'">
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label class="block text-slate-400 mb-1">Virtual Host</label>
                <input v-model="form.extra.vhost" type="text" placeholder="/" class="input-field font-mono" />
              </div>
              <div>
                <label class="block text-slate-400 mb-1">Management HTTP 端口</label>
                <input v-model.number="form.extra.managementPort" type="number" placeholder="15672" class="input-field font-mono" />
              </div>
            </div>
          </template>

          <template v-else-if="form.type === 'ROCKETMQ'">
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label class="block text-slate-400 mb-1">NameServer 地址列表（覆盖 Host:Port）</label>
                <input v-model="form.extra.nameServer" type="text" placeholder="127.0.0.1:9876" class="input-field font-mono" />
              </div>
              <div class="flex items-end pb-1.5">
                <label class="inline-flex items-center gap-2 text-slate-300 cursor-pointer">
                  <input v-model="form.extra.showSystemTopics" type="checkbox" class="rounded bg-slate-900 border-slate-700" />
                  显示系统内置 Topic
                </label>
              </div>
            </div>
          </template>

          <template v-else-if="form.type === 'KAFKA'">
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label class="block text-slate-400 mb-1">Bootstrap Servers（多节点逗号分隔）</label>
                <input v-model="form.extra.bootstrapServers" type="text" placeholder="127.0.0.1:9092" class="input-field font-mono" />
              </div>
              <div>
                <label class="block text-slate-400 mb-1">SASL 认证机制</label>
                <select v-model="form.extra.saslMechanism" class="input-field">
                  <option value="NONE">无 (PLAINTEXT / SSL)</option>
                  <option value="PLAIN">PLAIN</option>
                  <option value="SCRAM-SHA-256">SCRAM-SHA-256</option>
                  <option value="SCRAM-SHA-512">SCRAM-SHA-512</option>
                </select>
              </div>
            </div>
          </template>

          <template v-else-if="form.type === 'ACTIVEMQ'">
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label class="block text-slate-400 mb-1">内核模式</label>
                <select v-model="form.extra.activeMqMode" class="input-field">
                  <option value="CLASSIC">ActiveMQ Classic (OpenWire)</option>
                  <option value="ARTEMIS">ActiveMQ Artemis</option>
                </select>
              </div>
              <div>
                <label class="block text-slate-400 mb-1">Jolokia HTTP API URL（可选，用于队列指标）</label>
                <input v-model="form.extra.jolokiaUrl" type="text" placeholder="http://127.0.0.1:8161/api/jolokia" class="input-field font-mono" />
              </div>
            </div>
          </template>

          <template v-else-if="form.type === 'REDIS'">
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label class="block text-slate-400 mb-1">Database 索引</label>
                <input v-model.number="form.extra.redisDb" type="number" min="0" max="15" placeholder="0" class="input-field font-mono" />
              </div>
            </div>
          </template>

          <template v-else-if="form.type === 'MQTT'">
            <div class="grid grid-cols-2 gap-3">
              <div>
                <label class="block text-slate-400 mb-1">协议版本</label>
                <select v-model="form.extra.mqttVersion" class="input-field">
                  <option value="3">MQTT v3.1.1</option>
                  <option value="5">MQTT v5.0</option>
                </select>
              </div>
              <div>
                <label class="block text-slate-400 mb-1">Client ID（留空自动生成）</label>
                <input v-model="form.extra.mqttClientId" type="text" placeholder="mq-client-..." class="input-field font-mono" />
              </div>
            </div>
          </template>
        </div>

        <!-- TLS 开关 -->
        <div class="flex items-center gap-6">
          <label class="inline-flex items-center gap-2 text-slate-300 cursor-pointer">
            <input v-model="form.tlsEnabled" type="checkbox" class="rounded bg-slate-900 border-slate-700" />
            启用 TLS / SSL 加密
          </label>
          <label v-if="form.tlsEnabled" class="inline-flex items-center gap-2 text-slate-400 cursor-pointer">
            <input v-model="form.tlsSkipVerify" type="checkbox" class="rounded bg-slate-900 border-slate-700" />
            跳过证书校验（自签名证书）
          </label>
        </div>

        <!-- 测试结果提示 -->
        <div
          v-if="testResult"
          class="p-2.5 rounded-lg border text-xs flex items-center justify-between"
          :class="
            testResult.success
              ? 'bg-emerald-950/40 border-emerald-500/40 text-emerald-300'
              : 'bg-rose-950/40 border-rose-500/40 text-rose-300'
          "
        >
          <span>{{ testResult.message }}</span>
          <span class="font-mono text-[11px] opacity-80">{{ testResult.latencyMs }} ms</span>
        </div>
      </div>

      <div class="px-5 py-3.5 border-t border-slate-800 flex items-center justify-between bg-slate-950/50">
        <button
          @click="handleTest"
          :disabled="testing"
          class="px-3.5 py-1.5 rounded-md border border-slate-700 hover:bg-slate-800 text-xs text-slate-200 disabled:opacity-50 transition"
        >
          {{ testing ? '测试中...' : '测试连通性' }}
        </button>
        <div class="flex items-center gap-2">
          <button @click="$emit('close')" class="px-3.5 py-1.5 rounded-md text-xs text-slate-400 hover:text-slate-200">
            取消
          </button>
          <button
            @click="handleSave"
            :disabled="saving"
            class="px-4 py-1.5 rounded-md bg-indigo-600 hover:bg-indigo-500 text-white text-xs font-medium disabled:opacity-50 transition"
          >
            {{ saving ? '保存中...' : '保存连接' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, computed } from 'vue';
import { X } from 'lucide-vue-next';
import { mqApi } from '@/api/client';
import { useConnectionStore } from '@/stores/connections';
import { useWorkbenchStore } from '@/stores/workbench';
import { MQ_META, type ConnectionConfig, type MqType, type TestConnectionResult } from '@/types/mq';

const props = defineProps<{
  initial?: ConnectionConfig | null;
}>();

const emit = defineEmits<{
  (e: 'close'): void;
}>();

const connStore = useConnectionStore();
const workbench = useWorkbenchStore();

const editing = computed(() => !!props.initial?.id);
const testing = ref(false);
const saving = ref(false);
const testResult = ref<TestConnectionResult | null>(null);

const form = reactive<ConnectionConfig>({
  id: props.initial?.id,
  name: props.initial?.name || '',
  type: props.initial?.type || 'RABBITMQ',
  groupName: props.initial?.groupName || '默认分组',
  env: props.initial?.env || 'dev',
  host: props.initial?.host || '127.0.0.1',
  port: props.initial?.port || MQ_META[props.initial?.type || 'RABBITMQ'].defaultPort,
  username: props.initial?.username || '',
  password: props.initial?.password || '',
  tlsEnabled: props.initial?.tlsEnabled || false,
  tlsSkipVerify: props.initial?.tlsSkipVerify || false,
  extra: {
    vhost: '/',
    managementPort: 15672,
    saslMechanism: 'NONE',
    activeMqMode: 'CLASSIC',
    redisDb: 0,
    mqttVersion: '3',
    ...(props.initial?.extra || {})
  }
});

function selectType(t: MqType) {
  form.type = t;
  form.port = MQ_META[t].defaultPort;
  testResult.value = null;
}

async function handleTest() {
  testing.value = true;
  testResult.value = null;
  try {
    testResult.value = await mqApi.testConnection(form);
  } catch (err: any) {
    testResult.value = { success: false, latencyMs: 0, message: err.message };
  } finally {
    testing.value = false;
  }
}

async function handleSave() {
  if (!form.name.trim()) {
    workbench.notify('error', '请填写连接名称');
    return;
  }
  saving.value = true;
  try {
    await connStore.save(form);
    workbench.notify('success', editing.value ? '连接已更新' : '连接已创建');
    emit('close');
  } catch (err: any) {
    workbench.notify('error', `保存失败: ${err.message}`);
  } finally {
    saving.value = false;
  }
}
</script>

<style scoped>
@reference "../style.css";
.input-field {
  @apply w-full px-2.5 py-1.5 rounded-md bg-slate-950 border border-slate-800 text-xs text-slate-100 placeholder-slate-500 focus:outline-none focus:border-indigo-500;
}
</style>
