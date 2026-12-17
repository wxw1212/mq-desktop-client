package com.mqclient.adapter;

import com.mqclient.model.MqType;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class MqAdapterRegistry {
    private final Map<MqType, MqAdapter> adapters = new EnumMap<>(MqType.class);

    public MqAdapterRegistry(List<MqAdapter> adapterList) {
        for (MqAdapter adapter : adapterList) {
            adapters.put(adapter.getType(), adapter);
        }
    }

    public MqAdapter getAdapter(MqType type) {
        MqAdapter adapter = adapters.get(type);
        if (adapter == null) {
            throw new IllegalArgumentException("未找到对应的 MQ 驱动适配器: " + type);
        }
        return adapter;
    }
}
