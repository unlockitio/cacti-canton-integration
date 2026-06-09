// SPDX-License-Identifier: GPL-3.0

pragma solidity ^0.8.20;

import "@openzeppelin/contracts/access/AccessControl.sol";
import "@openzeppelin/contracts/token/ERC20/ERC20.sol";
import "@openzeppelin/contracts/utils/Strings.sol";

/**
 * @title OracleTestContract
 * The OracleTestContract is a example contract.
 */
contract OracleTestContract is AccessControl {

    bytes32 public constant ORACLE_ROLE = keccak256("ORACLE_ROLE");

    struct DataRecord {
        bytes32 id;
        string data;
    }

    struct DocumentRecord {
        string id;
        string hash;
        uint256 statusId;
        string typeId;
        string name;
        string description;
        string expireDate;
        string submitter;
        string relevantParties;
        bool exists;
    }

    event UpdatedData(bytes32 id, string data, uint256 nonce);
    event DocumentSaved(string id, string hash, uint256 statusId, string typeId, string name, string submitter, uint256 nonce);

    mapping(bytes32 => DataRecord) private records;
    mapping(string => DocumentRecord) private documents;

    uint256 private nonce = 0;

    function getNonce() external view returns (uint256) {
        return nonce;
    }

    function incrementNonce() internal onlyRole(ORACLE_ROLE) {
        nonce++;
    }

    constructor() {
        _grantRole(DEFAULT_ADMIN_ROLE, msg.sender);
        _grantRole(ORACLE_ROLE, msg.sender);
    }

    function setData(string memory data) external  onlyRole(ORACLE_ROLE) {
        bytes32 dataId = keccak256(abi.encode(data));

        records[dataId] = DataRecord(dataId, data);

        incrementNonce();

        emit UpdatedData(dataId, data, nonce);
    }

    function getData(bytes32 id) external view returns (string memory) {
        if (records[id].id == 0) {
            revert("Data not found");
        }
        return records[id].data;
    }

    function saveDocument(
        string memory id,
        string memory hash,
        uint256 statusId,
        string memory typeId,
        string memory name,
        string memory description,
        string memory expireDate,
        string memory submitter,
        string memory relevantParties
    ) external onlyRole(ORACLE_ROLE) {
        documents[id] = DocumentRecord(
            id,
            hash,
            statusId,
            typeId,
            name,
            description,
            expireDate,
            submitter,
            relevantParties,
            true
        );
        incrementNonce();
        emit DocumentSaved(id, hash, statusId, typeId, name, submitter, nonce);
    }

    function getDocument(string memory id) external view returns (DocumentRecord memory) {
        if (!documents[id].exists) {
            revert("Document not found");
        }
        return documents[id];
    }
}
