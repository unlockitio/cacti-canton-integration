
import json
import os
from pathlib import Path
from time import sleep

import requests

TEST_DATA = "DATA WRITTEN TO THE BLOCKCHAIN"
DATA_HASH = "0xd2a21947eed980d6266fd60e26f24379032c4fa65ed8c63b323e040ea2b57536"
DEFAULT_GATEWAY_URL = "http://localhost:4010/api/v1/@hyperledger/cactus-plugin-satp-hermes/oracle/execute"
DEFAULT_CONTRACT_ADDRESS = "0x5FbDB2315678afecb367f032d93F642f64180aa3"
DEFAULT_ARTIFACT_PATH = "../../../EVM/artifacts/contracts/OracleTestContract.sol/OracleTestContract.json"
CONFIG_PATH = Path(__file__).resolve().parent / ".generated" / "oracle-case-1.json"


def load_generated_config():
    if CONFIG_PATH.exists():
        with CONFIG_PATH.open("r", encoding="utf-8") as file:
            return json.load(file)
    return {}


CONFIG = load_generated_config()
GATEWAY_URL = os.environ.get("ORACLE_GATEWAY_EXECUTE_URL", CONFIG.get("gatewayExecuteUrl", DEFAULT_GATEWAY_URL))
CONTRACT_ADDRESS = os.environ.get("ORACLE_CONTRACT_ADDRESS", CONFIG.get("contractAddress", DEFAULT_CONTRACT_ADDRESS))
ARTIFACT_PATH = os.environ.get("ORACLE_CONTRACT_ARTIFACT", CONFIG.get("artifactPath", DEFAULT_ARTIFACT_PATH))

def execute_oracle(params):
    """
    Calls the /api/v1/@hyperledger/cactus-plugin-satp-hermes/oracle/execute endpoint
    with the given params as JSON body.

    Args:
        params (dict): The JSON payload to send.

    Returns:
        dict: The JSON response from the endpoint.
    """
    headers = {"Content-Type": "application/json"}
    response = requests.post(GATEWAY_URL, json=params, headers=headers)
    response.raise_for_status()
    return response.json()


def execute_update(file_path):
    """
    Calls the /api/v1/@hyperledger/cactus-plugin-satp-hermes/oracle/execute endpoint
    with the given file as JSON body.

    Args:
        file_path (str): The path to the JSON file to send.

    Returns:
        dict: The JSON response from the endpoint.
    """
    with open(file_path, 'r') as file:
        params = json.load(file)

    req_params = {
        'destinationNetworkId': { 'id': 'HardhatTestNetwork1', 'ledgerType': 'ETHEREUM' },
        'destinationContract': {
            "contractAbi": params["abi"],
            "contractName": params["contractName"],
            "contractBytecode": params["bytecode"],
            "contractAddress": CONTRACT_ADDRESS,
            "methodName": "setData",
            "params": [TEST_DATA]
        },
        'taskType': 'UPDATE'
    }

    return execute_oracle(req_params)

def execute_read(file_path):
    """
    Calls the /api/v1/@hyperledger/cactus-plugin-satp-hermes/oracle/execute endpoint
    with the given file as JSON body.

    Args:
        file_path (str): The path to the JSON file to send.

    Returns:
        dict: The JSON response from the endpoint.
    """
    with open(file_path, 'r') as file:
        params = json.load(file)

    req_params = {
        'sourceNetworkId': { 'id': 'HardhatTestNetwork1', 'ledgerType': 'ETHEREUM' },
        'sourceContract': {
            "contractAbi": params["abi"],
            "contractName": params["contractName"],
            "contractBytecode": params["bytecode"],
            "contractAddress": CONTRACT_ADDRESS,
            "methodName": "getData",
            "params": [DATA_HASH]
        },
        'taskType': 'READ'
    }

    return execute_oracle(req_params)


if __name__ == "__main__":
    print(f"First request will write '{TEST_DATA}' to the blockchain...")
    sleep(5)

    print(f"Using Gateway endpoint: {GATEWAY_URL}")
    print(f"Using contract address: {CONTRACT_ADDRESS}")
    print(f"Using contract artifact: {ARTIFACT_PATH}")

    update_response = execute_update(ARTIFACT_PATH)
    print("Response:", update_response)

    print("Waiting for 5 seconds before reading the data...")
    sleep(5)

    read_response = execute_read(ARTIFACT_PATH)
    print("Read Response:", read_response)