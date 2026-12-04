package com.okta.developer.gateway.web.rest.vm;

/**
 * View Model that stores the status of a service routed by the Gateway.
 */
public class ServiceStatusVM {

    public enum Status {
        UP,
        DOWN,
    }

    private String serviceId;

    private Status status;

    public String getServiceId() {
        return serviceId;
    }

    public void setServiceId(String serviceId) {
        this.serviceId = serviceId;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }
}
