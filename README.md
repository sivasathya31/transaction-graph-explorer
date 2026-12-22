# Transaction Graph Node Explorer

This is a small Spring Boot service for browsing a hierarchy of graph nodes, where every node
carries its own list of transactions. You give it a node id and it tells you where that node sits
in the tree (its level and its ancestors), who its direct children are, and what transactions
those children have. On top of that it can return a nested subtree up to a chosen depth and
totals for each level below the node.

## What you need

- JDK 17. The code is compiled with `release 17`. I built and tested it on OpenJDK 17.0.2, and
  it also runs fine on newer JDKs.
- Maven 3.6.3 or newer (I used 3.9.16).
- Spring Boot 3.5.7, which Maven downloads for you.

## Running it

From the project folder:

```bash
mvn spring-boot:run
```

If you'd rather run a jar:

```bash
mvn clean package
java -jar target/transaction-graph-explorer-1.0.0.jar
```

It starts on `http://localhost:8080` and loads the data from
`src/main/resources/transactions-graph-nodes.json`. If you want to try it with a different file,
pass its location on the command line:

```bash
java -jar target/transaction-graph-explorer-1.0.0.jar --graph.data-location=file:/path/to/graph.json
```

## Tests

```bash
mvn test
```

There are 34 tests in total. The index and service tests are plain unit tests that build a small
graph by hand, so they cover levels, orphans, the subtree, totals, filters and cycles without
starting Spring. The controller tests call the real endpoints through MockMvc against the real
dataset, and one extra test starts the app with a deliberately broken file that contains a cycle.

## Endpoints

### GET /api/graph/nodes/{id}

`{id}` is a node id like `N1`, not a transaction id.

The response gives you:

- the node itself: `id`, `parentId`, `name`, `accountNumber`. `parentId` is always included
  and is `null` for a root.
- `level`: 0 for a root, otherwise the parent's level plus one.
- `isRoot` and `isLeaf`. A node counts as a root if it has no parent or if its parent doesn't
  exist in the data. It's a leaf if nothing points to it as a parent.
- `parentMissing`: true only for orphans, so you can tell them apart from real roots.
- `parentChain`: the ancestors, starting at the root and ending at the direct parent.
- `children`: direct children only, sorted by id, each with its own level, child count and
  transaction count.
- `transactions`: the node's own transactions.
- `nextLevelTransactions`: every transaction belonging to the direct children. Each one has a
  `nodeId` so you know which child it came from.
- `levelAggregates`: totals for every level of the subtree (more on this below).

There's one optional parameter, `maxDepth`. It defaults to 1 and can go up to 5. When it's above
1, the response also includes a `childrenTree` that nests children that many levels deep. If a
node in the tree has more children below the cut-off, it's marked `truncated: true`, which tells
you "there's more here" rather than "this is a leaf".

#### About the level totals

`levelAggregates` has one entry per level, starting with the node itself (`depth` 0) and going
all the way down the subtree. `maxDepth` only affects `childrenTree`, not these totals. Each entry
looks like this:

```json
{ "level": 1, "depth": 1, "nodeCount": 2, "transactionCount": 10,
  "amountsByCurrency": { "INR": { "credit": 7750.0, "debit": 7500.0, "net": 250.0, "gross": 15250.0 } } }
```

`level` is the position in the whole graph and `depth` is how far below the requested node it
is. The brief asked me to define what "total amount" means. A single number would be misleading
when debits and credits are mixed, so I report four:

- `credit`: the sum of all CREDIT amounts
- `debit`: the sum of all DEBIT amounts
- `net`: credit minus debit
- `gross`: credit plus debit, i.e. the total money that moved

The totals are kept per currency. Every transaction in the sample data is INR, but this way a
USD amount would never get added to an INR one.

### GET /api/graph/nodes/{id}/children-transactions

This returns the node's details and level, plus the transactions of its direct children that
match the filters you pass. All filters are optional, and if you use more than one, a
transaction has to match all of them.

- `minAmount` and `maxAmount`: both inclusive. Neither can be negative, and `minAmount` can't be
  bigger than `maxAmount`.
- `txnType`: one of `POS`, `ATM`, `TRANSFER` or `SALARY`. Case doesn't matter.
- `direction`: `CREDIT` or `DEBIT`. The brief didn't ask for this one, but it was cheap to add.

Along with the matching `transactions`, the response echoes the `filters` it applied and gives a
`childCount` and a `matchCount`.

### Errors

All errors come back in the same shape:

```json
{ "error": "NODE_NOT_FOUND", "message": "Graph node N999 does not exist" }
```

| Status | `error`                | When it happens                                         |
|--------|------------------------|---------------------------------------------------------|
| 404    | `NODE_NOT_FOUND`       | There's no node with that id                            |
| 400    | `INVALID_MAX_DEPTH`    | `maxDepth` is outside 0–5                               |
| 400    | `INVALID_PARAMETER`    | A parameter has the wrong type, e.g. `maxDepth=abc`     |
| 400    | `INVALID_TXN_TYPE`     | Unknown `txnType`. The message lists the valid ones     |
| 400    | `INVALID_DIRECTION`    | Unknown `direction`                                     |
| 400    | `INVALID_AMOUNT_RANGE` | A negative amount, or `minAmount` greater than `maxAmount` |
| 500    | `GRAPH_CYCLE_DETECTED` | The parent links loop back on themselves. `details.cycle` shows the loop, e.g. `["C2","C1","C3","C2"]` |
| 404    | `NOT_FOUND`            | The URL doesn't match any endpoint                      |

## Trying it out

With the app running on port 8080, these are good ones to start with. `scripts/curl-examples.sh`
runs all of them and a few more.

```bash
curl http://localhost:8080/api/graph/nodes/N1                    # root with 2 children and 10 child transactions
curl http://localhost:8080/api/graph/nodes/N8                    # level 3, chain N1 > N2 > N4, a leaf
curl http://localhost:8080/api/graph/nodes/N19                   # orphan: its parent N99 doesn't exist
curl http://localhost:8080/api/graph/nodes/N999                  # 404
curl "http://localhost:8080/api/graph/nodes/N1?maxDepth=3"       # nested tree, 3 levels deep
curl "http://localhost:8080/api/graph/nodes/N1?maxDepth=9"       # 400
curl "http://localhost:8080/api/graph/nodes/N1/children-transactions?txnType=POS"
curl "http://localhost:8080/api/graph/nodes/N1/children-transactions?minAmount=1400&maxAmount=1600"
```

Here's a trimmed-down response for `N8`:

```json
{
  "id": "N8", "parentId": "N4", "name": "Node 8", "accountNumber": "ACC1008",
  "level": 3, "isRoot": false, "isLeaf": true, "parentMissing": false,
  "parentChain": [
    { "id": "N1", "parentId": null, "level": 0, "childCount": 2, "transactionCount": 5, ... },
    { "id": "N2", "parentId": "N1", "level": 1, ... },
    { "id": "N4", "parentId": "N2", "level": 2, ... }
  ],
  "children": [],
  "transactions": [ { "txnId": "T36", "direction": "DEBIT", "txnType": "SALARY", "amount": 2800.0, ... } ],
  "nextLevelTransactions": [],
  "maxDepth": 1,
  "levelAggregates": [ { "level": 3, "depth": 0, "nodeCount": 1, "transactionCount": 5, ... } ]
}
```

## Assumptions and decisions

Orphans. A node whose parent isn't in the data (N19, which points at N99) is treated as a root:
level 0, an empty parent chain and `isRoot: true`. I also set `parentMissing: true` on it so it
doesn't look exactly like a real root. If an orphan had children, their levels would be counted
from the orphan.

The `maxDepth` range. The brief says the maximum is 5, but it also says to reject values below 0
or above 10, which leaves 6–10 unclear. I went with 0–5 and return a 400 for anything else.
`maxDepth=0` and `maxDepth=1` give the same result, because the flat `children` list is always
there anyway.

Why a cycle is a 500 and not a 400. If the parent links form a loop, the request is fine and the
data is broken, so it's a server-side problem. The response includes the loop itself so whoever
owns the data can fix it.

Ordering. The input file isn't assumed to be sorted. Children and child transactions come back
sorted by node id in natural order, so `N2` comes before `N10`. A node's own transactions stay in
the order they appear in the file.

Money is read into `BigDecimal` rather than `double`, so the totals add up exactly.

The data is loaded once at startup and never changes. If the file is missing or can't be parsed,
or two nodes share an id, the app refuses to start instead of serving half-broken data.

For how the code works inside, see [DESIGN.md](DESIGN.md).
