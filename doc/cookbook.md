# globs-view cookbook

`org.globsframework:globs-view` — query a collection of Globs by **breakdown and output** (the pivot-table
shape): group by a series of dimensions, aggregate measures, get back a hierarchical tree — or a flat CSV
export. The dimensions are not written in code: they are discovered from the `GlobType`, published as a
*dictionary*, and picked by name in the request. That is what makes it an endpoint an interactive UI can
drive. Read the core cookbook first. Every snippet is executed by
`src/test/java/org/globsframework/view/doc/CookbookTest.java`: keep the two in sync.

```java
import org.globsframework.view.*;              // ViewEngine, ViewEngineImpl, View, ViewBuilder
import org.globsframework.view.model.*;        // DictionaryType, ViewRequestType, ViewBreakdown, ViewOutput, …
```

## The three steps: dictionary, request, view

```java
ViewEngine viewEngine = new ViewEngineImpl();

// 1. the dictionary: every dimension found on the type (descends into GlobField / GlobArrayField)
Glob dictionary = viewEngine.createDictionary(Sale.TYPE);
Glob[] breakdowns = dictionary.get(DictionaryType.breakdowns);

// 2. the request: ordered breakdowns (the nesting of the result tree) + output measures
MutableGlob request = ViewRequestType.TYPE.instantiate()
        .set(ViewRequestType.breakdowns, new Glob[]{br("region", breakdowns), br("product", breakdowns)})
        .set(ViewRequestType.output, new Glob[]{
                ViewOutput.TYPE.instantiate()
                        .set(ViewOutput.uniqueName, br("amount", breakdowns).get(ViewBreakdown.uniqueName))
                        .set(ViewOutput.name, "total")
        });

// 3. the view
ViewBuilder viewBuilder = viewEngine.buildView(dictionary, request);
View view = viewBuilder.createView();
View.Append appender = view.getAppender(Sale.TYPE);
sales.forEach(appender::add);
appender.complete();
Glob result = view.toGlob();      // the breakdown tree, each node carrying its aggregated outputs
```

with the `br` helper picking a breakdown in the dictionary by its field name:

```java
static Glob br(String name, Glob[] breakdowns) {
    for (Glob breakdown : breakdowns) {
        if (breakdown.get(SimpleBreakdown.fieldName).equals(name)) {
            return ViewBreakdown.TYPE.instantiate()
                    .set(ViewBreakdown.uniqueName, breakdown.get(SimpleBreakdown.uniqueName));
        }
    }
    throw new RuntimeException(name + " not found in the dictionary");
}
```

## Reading the result

`view.toGlob()` returns a tree: each node has `name`, `nodeName` (the dimension), `__children__`, and the
aggregated outputs under their request `name` (`"total"` here). Encode it with globs-gson to serve it as
JSON. `View.Accepted accepter = view.getAccepter()` lets a caller declare which breakdowns are wanted before
the data flows.

## Serving it over HTTP or CSV

`org.globsframework.view.server.HttpViewServer` exposes dictionary + view endpoints (driven by globs-http),
and `CsvExporter` renders a view as a flat CSV. `Source` / `SourceNameType` name the data source an
interactive UI picks.

## Annotations

| Annotation | Effect |
| --- | --- |
| `IsSensibleData` | marks a dimension as sensitive (UIs may hide it) |
| `StringAsDouble` | a String field usable as a numeric measure |

## Pitfalls

- The request references dimensions by the dictionary's `uniqueName`, not by the Java field name — use the
  `br(...)` lookup helper.
- The order of `breakdowns` in the request is the nesting order of the result tree.
