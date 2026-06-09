package com.unlockit.api.dto;

public class DocumentTransferRequest {
    private DocumentDto document;
    private String networkId;
    private String ledgerType;
    private String destinationContractAddress;
    private String taskType;

    public DocumentTransferRequest() {}

    public DocumentDto getDocument() {
        return document;
    }

    public void setDocument(DocumentDto document) {
        this.document = document;
    }

    public String getNetworkId() {
        return networkId;
    }

    public void setNetworkId(String networkId) {
        this.networkId = networkId;
    }

    public String getLedgerType() {
        return ledgerType;
    }

    public void setLedgerType(String ledgerType) {
        this.ledgerType = ledgerType;
    }

    public String getDestinationContractAddress() {
        return destinationContractAddress;
    }

    public void setDestinationContractAddress(String destinationContractAddress) {
        this.destinationContractAddress = destinationContractAddress;
    }

    public String getTaskType() {
        return taskType;
    }

    public void setTaskType(String taskType) {
        this.taskType = taskType;
    }
}
