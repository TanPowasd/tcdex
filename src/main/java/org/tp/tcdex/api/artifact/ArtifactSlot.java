package org.tp.tcdex.api.artifact;

/**
 * 原神式圣遗物 5 部位。
 */
public enum ArtifactSlot {
    FLOWER("artifact_flower"),
    PLUME("artifact_plume"),
    SANDS("artifact_sands"),
    GOBLET("artifact_goblet"),
    CIRCLET("artifact_circlet");

    private final String id;

    ArtifactSlot(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
