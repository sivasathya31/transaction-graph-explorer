#!/usr/bin/env bash
# Calls every endpoint and error case. Usage: ./scripts/curl-examples.sh [base-url]
BASE="${1:-http://localhost:8080}/api/graph/nodes"

call() {
  echo "=== GET $1"
  curl -s -w '\n--- HTTP %{http_code}\n\n' "$1"
}

call "$BASE/N1"                                   # root with children N2, N3
call "$BASE/N8"                                   # level 3, chain N1 > N2 > N4
call "$BASE/N17"                                  # level 3 in the second tree (N14 > N15 > N16)
call "$BASE/N19"                                  # orphan: parent N99 is missing -> level 0, isRoot
call "$BASE/N999"                                 # 404 NODE_NOT_FOUND
call "$BASE/N1?maxDepth=3"                        # nested childrenTree
call "$BASE/N14?maxDepth=2"                       # tree with a truncated branch
call "$BASE/N1?maxDepth=9"                        # 400 INVALID_MAX_DEPTH
call "$BASE/N1?maxDepth=abc"                      # 400 INVALID_PARAMETER
call "$BASE/N1/children-transactions"             # all child transactions
call "$BASE/N1/children-transactions?txnType=POS"
call "$BASE/N1/children-transactions?minAmount=1400&maxAmount=1600"
call "$BASE/N1/children-transactions?txnType=atm&minAmount=1500&direction=CREDIT"
call "$BASE/N1/children-transactions?txnType=CHEQUE"              # 400 INVALID_TXN_TYPE
call "$BASE/N1/children-transactions?minAmount=2000&maxAmount=10" # 400 INVALID_AMOUNT_RANGE
