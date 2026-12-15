package com.erp.api.modules.demo;

public interface DemoStep {
    int order();
    void run(DemoContext ctx);
}
