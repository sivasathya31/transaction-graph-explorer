# Design notes

These notes explain how the service works inside and why I built it this way. For how to run
it and what the endpoints return, see the [README](README.md).

## How the code is organised

```
com.example.graph
├── model/       GraphNode, NodeTransaction, GraphDataset (records that mirror the JSON), TxnType, Direction
├── index/       GraphIndex (the in-memory lookups) and NodeIdComparator
├── config/      GraphDataConfig, which loads the JSON at startup
├── service/     GraphService (level, chain, tree, totals, filtering) and TransactionFilter
├── web/         GraphController, GlobalExceptionHandler and the response records in dto/
└── exception/   NodeNotFoundException, InvalidRequestException, GraphCycleException, GraphDataException
```

Dependencies only go one way: web calls service, service uses the index, and the index holds
the model. `GraphIndex` and `GraphService` are plain Java classes with no Spring in them, which
is why most of the tests can run without starting the application.

## Loading the data

At startup, `GraphDataConfig` reads the file named by `graph.data-location`. By default that's
`classpath:transactions-graph-nodes.json`. It's parsed with the `ObjectMapper` Spring already
provides, straight into a `GraphDataset`, which is just a list of `GraphNode`s. Nodes and
transactions are immutable records, and amounts are `BigDecimal` so totals add up exactly.

`GraphIndex` then builds two read-only maps:

- `nodeById` finds a node from its id. It's a `TreeMap` with a comparator that sorts ids
  naturally, so `N2` comes before `N10`. A lookup costs O(log n), which makes no practical
  difference for 20 nodes and keeps every listing in a predictable order.
- `childrenByParentId` maps each parent id to its children, already sorted. Finding a node's
  direct children is a single map lookup. It's built in one pass over all the nodes, so the order
  of the file doesn't matter.

A few checks happen once at startup. A blank or duplicate id stops the app from starting,
because there's no sensible way to answer requests against that data. Orphans and cycles are
different: I only log a warning for them. The rest of the graph is still usable, and any request
that touches the broken part gets a clear error.

Nothing changes after startup, so every request thread can share the index without locking.

## Working out the level and the parent chain

`GraphService.ancestryOf(node)` walks up the `parentId` links:

```
visited = {node.id}; chain = []
p = node.parentId
while p != null:
    parent = nodeById[p]
    if parent is missing -> stop; it's an orphan (parentMissing = chain is empty)
    if p is in visited   -> throw GraphCycleException with the loop
    add p to visited; add parent to chain; p = parent.parentId
reverse(chain)           -> now it runs root first
level = chain.size()
```

That one walk gives me everything I need:

- `parentChain` is the reversed chain, running from the root down to the direct parent.
- `level` is the number of ancestors that actually exist. That matches the definition in the
  brief ("0 for roots, parent's level + 1 otherwise"), and orphans come out at 0 without any
  special case.
- `isRoot` is `parentId == null || parentMissing`.
- `isLeaf` means the node has no entry in `childrenByParentId`.

The walk is O(depth). I compute it on every request rather than storing it. With this much data
the cost is nothing, and it means there's no stored value that could get out of sync. The
scaling section below covers what I'd change for a big graph.

## Children, child transactions and the nested tree

`children` comes straight from `childrenByParentId`, so it can only ever contain direct children.
`nextLevelTransactions` is all of those children's transactions in one list. Each one is tagged
with the `nodeId` it came from, because otherwise a flat list loses that information.

`childrenTree` (only built when `maxDepth > 1`) is a recursive depth-first walk that stops at
`maxDepth`. Since `maxDepth` is capped at 5, recursion is perfectly safe here. The walk keeps a
`visited` set and throws if it reaches the same node twice. When a node has children that the
depth limit cut off, I mark it `truncated: true`. Without that, a client couldn't tell a real leaf
from a node that simply wasn't expanded.

## Level totals

For `levelAggregates` I do a breadth-first walk over the whole subtree, one level at a time,
again with a `visited` set. For each level I count the nodes and transactions, and for each
currency I add up credits and debits, then work out `net` (credit minus debit) and `gross`
(credit plus debit).

I report several numbers because "total amount" is ambiguous when debits and credits are mixed:
it could reasonably mean any of those four. Grouping by currency means amounts in different
currencies never get added together.

## Orphans

An orphan is a node whose `parentId` is set but doesn't match any node in the data. In the sample
that's N19, which points at N99. I treat it as a root: level 0, an empty `parentChain` and
`isRoot: true`. `isLeaf` is still based on its real children. I also set `parentMissing: true` so
a client can tell it apart from a genuine root.

If an orphan had children of its own, their levels would be counted from the orphan, so a child
of N19 would be at level 1. Only the node whose own parent is missing gets `parentMissing: true`;
its descendants just have an orphan at the top of their chain.

## Cycles

The sample data doesn't contain a cycle, but the brief says future data might, so I check in
three places:

1. At startup. `GraphIndex.findCycles()` visits each node once (O(n) overall) and logs every
   loop it finds, for example `C1 -> C3 -> C2 -> C1`.
2. When walking up. `ancestryOf` tracks the ids it has seen in a `LinkedHashSet`. The moment it
   meets one again it throws `GraphCycleException`, with the exact loop cut out of the visit
   order. A node that is its own parent is caught the same way.
3. When walking down. The tree builder and the totals walk each keep their own `visited` set.
   In practice every request walks up first, so a cycle gets caught there. The downward checks
   are a safety net, and the brief asks for them explicitly.

`GlobalExceptionHandler` turns the exception into a 500 with `GRAPH_CYCLE_DETECTED` and the loop
in `details.cycle`. I chose 500 over 400 because the client did nothing wrong; it's the data
that's broken. Every walk is bounded by the number of nodes, so a bad file can't cause an
infinite loop or a stack overflow.

## Errors and validation

Every error uses the same small record, `ApiError`, with `error`, `message` and, when there's
something useful to add, `details`. The `maxDepth` range is checked in the service, and the amount
range is checked when a `TransactionFilter` is created. `txnType` and `direction` are parsed into
enums ignoring case, and an unknown value is rejected with a message that lists the valid ones.
Spring's own type errors, like `maxDepth=abc`, become `INVALID_PARAMETER`. Anything unexpected
becomes a plain 500, and the stack trace goes to the log, not into the response.

## If this had to scale or grow

For a much bigger graph I'd stop computing ancestry per request. One topological sort at startup
(parents before children) would let me store each node's level and parent chain, making the
level lookup O(1). The same sort finds cycles for free, since any node it can't place is in one.
I'd also store each subtree's totals so the level totals don't need a full walk every time.

If the data needed to change while the app is running, I'd put `GraphIndex` behind an interface
and swap in a freshly built index on reload, holding it in an `AtomicReference`. Readers never
block, and they always see a consistent snapshot. Applying updates one at a time would mean
keeping the stored levels and totals in step for whichever subtree changed.

With a relational database, nodes would go in a table with a `parent_id` column and an index on
it. The parent chain and subtrees could come from recursive queries (`WITH RECURSIVE`), with a
depth limit or a path column to stop them looping. If the workload was mostly traversals, a graph
database would be worth a look.

A few smaller things I'd add for real use:

- paging (`page` and `size`) on the longer transaction lists
- more filters such as date range or currency, which only means adding fields to
  `TransactionFilter`
- caching for frequently requested nodes, Actuator for health checks and metrics, OpenAPI docs,
  and rate limiting
- checking the data file against a JSON Schema at startup
