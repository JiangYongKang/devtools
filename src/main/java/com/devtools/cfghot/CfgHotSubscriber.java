package com.devtools.cfghot;

@FunctionalInterface
public interface CfgHotSubscriber {

    void onEvent(CfgHotEvent event);
}
