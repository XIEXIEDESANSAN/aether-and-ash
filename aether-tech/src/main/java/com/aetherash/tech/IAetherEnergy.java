package com.aetherash.tech;

public interface IAetherEnergy {
    int getEnergy();
    int getMaxEnergy();
    int receiveEnergy(int maxReceive);
    boolean canReceive();
}
