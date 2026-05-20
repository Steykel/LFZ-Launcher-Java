package com.lfz.models;

public class Instance {
    private String name;
    private String version;
    private String type; // VANILLA or FABRIC
    private String ram;

    public Instance(String name, String version, String type, String ram) {
        this.name = name;
        this.version = version;
        this.type = type;
        this.ram = ram;
    }

    public String getName() { return name; }
    public String getVersion() { return version; }
    public String getType() { return type; }
    public String getRam() { return ram; }
    public void setRam(String ram) { this.ram = ram; }

    @Override
    public String toString() {
        return name + " (" + type + " " + version + ")";
    }
}
