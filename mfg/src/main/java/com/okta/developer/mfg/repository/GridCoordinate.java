package com.okta.developer.mfg.repository;

/**
 * A coarse grid coordinate accepted by the nearby grid cache persistence methods. Defined in the repository layer
 * so persistence does not depend on the service-layer grid helper.
 */
public interface GridCoordinate {
    int gridX();

    int gridY();
}
