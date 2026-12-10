package com.ai.kb.evaluation.domain;

/**
 * 失败归因：定位是召回、权限还是排序环节的问题。
 */
public enum FailureCategory {
    NO_RECALL,
    FILTERED,
    RANKED_OUT
}
