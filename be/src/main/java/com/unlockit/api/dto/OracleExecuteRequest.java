package com.unlockit.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

public class OracleExecuteRequest {
    private NetworkIdentification destinationNetworkId;
    private DestinationContract destinationContract;
    private String taskType = "UPDATE";

    public OracleExecuteRequest() {}

    public NetworkIdentification getDestinationNetworkId() {
        return destinationNetworkId;
    }

    public void setDestinationNetworkId(NetworkIdentification destinationNetworkId) {
        this.destinationNetworkId = destinationNetworkId;
    }

    public DestinationContract getDestinationContract() {
        return destinationContract;
    }

    public void setDestinationContract(DestinationContract destinationContract) {
        this.destinationContract = destinationContract;
    }

    public String getTaskType() {
        return taskType;
    }

    public void setTaskType(String taskType) {
        this.taskType = taskType;
    }

    public static class NetworkIdentification {
        private String id;
        private String ledgerType;

        public NetworkIdentification() {}

        public NetworkIdentification(String id, String ledgerType) {
            this.id = id;
            this.ledgerType = ledgerType;
        }

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getLedgerType() {
            return ledgerType;
        }

        public void setLedgerType(String ledgerType) {
            this.ledgerType = ledgerType;
        }
    }

    public static class DestinationContract {
        private Object contractAbi;
        private String contractName;
        private String contractBytecode;
        private String contractAddress;
        private String methodName;
        private Object[] params;

        @JsonProperty("contractAbi")
        public Object getContractAbi() {
            return contractAbi;
        }

        public void setContractAbi(Object contractAbi) {
            this.contractAbi = contractAbi;
        }

        public String getContractName() {
            return contractName;
        }

        public void setContractName(String contractName) {
            this.contractName = contractName;
        }

        public String getContractBytecode() {
            return contractBytecode;
        }

        public void setContractBytecode(String contractBytecode) {
            this.contractBytecode = contractBytecode;
        }

        public String getContractAddress() {
            return contractAddress;
        }

        public void setContractAddress(String contractAddress) {
            this.contractAddress = contractAddress;
        }

        public String getMethodName() {
            return methodName;
        }

        public void setMethodName(String methodName) {
            this.methodName = methodName;
        }

        public Object[] getParams() {
            return params;
        }

        public void setParams(Object[] params) {
            this.params = params;
        }

        @SuppressWarnings("unchecked")
        public void setArtifact(Map<String, Object> artifact) {
            this.contractAbi = artifact.get("abi");
            this.contractName = (String) artifact.getOrDefault("contractName", "OracleTestContract");
            Object bytecodeValue = artifact.get("bytecode");
            this.contractBytecode = bytecodeValue != null ? bytecodeValue.toString() : null;
        }
    }
}
