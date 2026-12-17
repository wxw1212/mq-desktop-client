export type MqType = 'RABBITMQ' | 'ROCKETMQ' | 'KAFKA' | 'ACTIVEMQ' | 'REDIS' | 'MQTT';

export type Capability =
  | 'TOPICS'
  | 'QUEUES'
  | 'EXCHANGES'
  | 'BINDINGS'
  | 'CONSUMER_GROUPS'
  | 'PEEK_MESSAGES'
  | 'LIVE_CONSUME'
  | 'PUBLISH'
  | 'DELAY_MESSAGE'
  | 'SEARCH_MESSAGES'
  | 'CREATE_RESOURCE'
  | 'DELETE_RESOURCE'
  | 'PURGE_RESOURCE'
  | 'DLQ_MANAGEMENT'
  | 'RESET_OFFSET'
  | 'PUB_SUB'
  | 'STREAMS'
  | 'TOPIC_TREE';

export interface ConnectionConfig {
  id?: string;
  name: string;
  type: MqType;
  groupName: string;
  env: 'dev' | 'test' | 'staging' | 'prod' | string;
  host: string;
  port?: number;
  username?: string;
  password?: string;
  tlsEnabled: boolean;
  tlsSkipVerify: boolean;
  extra: Record<string, any>;
  createdAt?: number;
  updatedAt?: number;
}

export interface TestConnectionResult {
  success: boolean;
  latencyMs: number;
  message: string;
  serverVersion?: string;
}

export interface SessionInfo {
  sessionId: string;
  connectionId: string;
  connectionName: string;
  type: MqType;
  env: string;
  capabilities: Capability[];
  connectedAt: number;
}

export interface ResourceSummary {
  name: string;
  resourceType: string;
  messageCount: number;
  partitionCount: number;
  consumerCount: number;
  status: string;
  attributes: Record<string, any>;
}

export interface ConsumerGroupInfo {
  groupId: string;
  state: string;
  totalLag: number;
  memberCount: number;
  partitionOffsets: Array<Record<string, any>>;
}

export interface ResourceDetail {
  name: string;
  resourceType: string;
  messageCount: number;
  consumerCount: number;
  partitions: Array<Record<string, any>>;
  bindings: Array<Record<string, any>>;
  consumerGroups: ConsumerGroupInfo[];
  config: Record<string, any>;
}

export interface MqMessage {
  id: string;
  destination: string;
  payload: string;
  payloadFormat: 'json' | 'text' | 'hex' | string;
  headers: Record<string, string>;
  timestamp: number;
  partition?: number;
  offset?: number;
  key?: string;
  routingKey?: string;
  tag?: string;
  qos?: number;
  retained?: boolean;
  redelivered?: boolean;
}

export interface MqMeta {
  type: MqType;
  label: string;
  shortLabel: string;
  defaultPort: number;
  badgeClass: string;
  accentColor: string;
  description: string;
}

export const MQ_META: Record<MqType, MqMeta> = {
  RABBITMQ: {
    type: 'RABBITMQ',
    label: 'RabbitMQ',
    shortLabel: 'RMQ',
    defaultPort: 5672,
    badgeClass: 'bg-orange-500/15 text-orange-400 border-orange-500/30',
    accentColor: '#f97316',
    description: 'AMQP 0-9-1 + Management HTTP API'
  },
  ROCKETMQ: {
    type: 'ROCKETMQ',
    label: 'RocketMQ',
    shortLabel: 'Rocket',
    defaultPort: 9876,
    badgeClass: 'bg-sky-500/15 text-sky-400 border-sky-500/30',
    accentColor: '#0ea5e9',
    description: 'Apache RocketMQ 4.x / 5.x (NameServer + ACL)'
  },
  KAFKA: {
    type: 'KAFKA',
    label: 'Apache Kafka',
    shortLabel: 'Kafka',
    defaultPort: 9092,
    badgeClass: 'bg-purple-500/15 text-purple-400 border-purple-500/30',
    accentColor: '#a855f7',
    description: 'Kafka Bootstrap + SASL / TLS'
  },
  ACTIVEMQ: {
    type: 'ACTIVEMQ',
    label: 'ActiveMQ / Artemis',
    shortLabel: 'AMQ',
    defaultPort: 61616,
    badgeClass: 'bg-rose-500/15 text-rose-400 border-rose-500/30',
    accentColor: '#f43f5e',
    description: 'Classic OpenWire / Artemis JMS + Jolokia'
  },
  REDIS: {
    type: 'REDIS',
    label: 'Redis',
    shortLabel: 'Redis',
    defaultPort: 6379,
    badgeClass: 'bg-red-500/15 text-red-400 border-red-500/30',
    accentColor: '#ef4444',
    description: 'Redis Streams & Pub/Sub'
  },
  MQTT: {
    type: 'MQTT',
    label: 'MQTT',
    shortLabel: 'MQTT',
    defaultPort: 1883,
    badgeClass: 'bg-teal-500/15 text-teal-400 border-teal-500/30',
    accentColor: '#14b8a6',
    description: 'MQTT v3.1.1 / v5.0 Broker'
  }
};
