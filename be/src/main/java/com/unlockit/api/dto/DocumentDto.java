package com.unlockit.api.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DocumentDto {

    @JsonProperty("documentId")
    @JsonAlias("id")
    private String documentId;

    private String hash;
    private Long statusId;
    private String typeId;
    private String name;
    private String description;
    private String expireDate;
    private String submitter;
    private List<String> relevantParties = new ArrayList<>();
    private String damlContractId;
    private String templateId;

    public DocumentDto() {}

    public String getDocumentId() {
        return documentId;
    }

    public void setDocumentId(String documentId) {
        this.documentId = documentId;
    }

    @JsonProperty("id")
    public String getId() {
        return documentId;
    }

    @JsonProperty("id")
    public void setId(String id) {
        this.documentId = id;
    }

    public String getHash() {
        return hash;
    }

    public void setHash(String hash) {
        this.hash = hash;
    }

    public Long getStatusId() {
        return statusId;
    }

    public void setStatusId(Long statusId) {
        this.statusId = statusId;
    }

    public String getTypeId() {
        return typeId;
    }

    public void setTypeId(String typeId) {
        this.typeId = typeId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getExpireDate() {
        return expireDate;
    }

    public void setExpireDate(String expireDate) {
        this.expireDate = expireDate;
    }

    public String getSubmitter() {
        return submitter;
    }

    public void setSubmitter(String submitter) {
        this.submitter = submitter;
    }

    public List<String> getRelevantParties() {
        return relevantParties;
    }

    public void setRelevantParties(List<String> relevantParties) {
        this.relevantParties = relevantParties;
    }

    public String getDamlContractId() {
        return damlContractId;
    }

    public void setDamlContractId(String damlContractId) {
        this.damlContractId = damlContractId;
    }

    public String getTemplateId() {
        return templateId;
    }

    public void setTemplateId(String templateId) {
        this.templateId = templateId;
    }
}
