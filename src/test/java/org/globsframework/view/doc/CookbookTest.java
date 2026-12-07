package org.globsframework.view.doc;

import org.globsframework.core.metamodel.GlobType;
import org.globsframework.core.metamodel.GlobTypeBuilder;
import org.globsframework.core.metamodel.GlobTypeBuilderFactory;
import org.globsframework.core.metamodel.fields.DoubleField;
import org.globsframework.core.metamodel.fields.StringField;
import org.globsframework.core.model.Glob;
import org.globsframework.core.model.MutableGlob;
import org.globsframework.json.GSonUtils;
import org.globsframework.view.View;
import org.globsframework.view.ViewBuilder;
import org.globsframework.view.ViewEngine;
import org.globsframework.view.ViewEngineImpl;
import org.globsframework.view.model.*;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

/**
 * Executes the snippets and claims of {@code doc/cookbook.md}. When one of them changes, change the
 * other.
 */
public class CookbookTest {

    public static class Sale {
        public static final GlobType TYPE;
        public static final StringField REGION;
        public static final StringField PRODUCT;
        public static final DoubleField AMOUNT;

        static {
            GlobTypeBuilder builder = GlobTypeBuilderFactory.create("Sale");
            REGION = builder.declareStringField("region");
            PRODUCT = builder.declareStringField("product");
            AMOUNT = builder.declareDoubleField("amount");
            TYPE = builder.build();
        }
    }

    static Glob br(String name, Glob[] breakdowns) {
        for (Glob breakdown : breakdowns) {
            if (breakdown.get(SimpleBreakdown.fieldName).equals(name)) {
                return ViewBreakdown.TYPE.instantiate()
                        .set(ViewBreakdown.uniqueName, breakdown.get(SimpleBreakdown.uniqueName));
            }
        }
        throw new RuntimeException(name + " not found in " + Arrays.stream(breakdowns)
                .map(glob -> glob.get(SimpleBreakdown.fieldName)).collect(Collectors.joining(", ")));
    }

    @Test
    public void breakdownTreeAggregatesOutputs() {
        ViewEngine viewEngine = new ViewEngineImpl();
        Glob dictionary = viewEngine.createDictionary(Sale.TYPE);
        Glob[] breakdowns = dictionary.get(DictionaryType.breakdowns);

        MutableGlob request = ViewRequestType.TYPE.instantiate()
                .set(ViewRequestType.breakdowns, new Glob[]{br("region", breakdowns), br("product", breakdowns)})
                .set(ViewRequestType.output, new Glob[]{
                        ViewOutput.TYPE.instantiate()
                                .set(ViewOutput.uniqueName, br("amount", breakdowns).get(ViewBreakdown.uniqueName))
                                .set(ViewOutput.name, "total")
                });

        ViewBuilder viewBuilder = viewEngine.buildView(dictionary, request);
        View view = viewBuilder.createView();
        View.Append appender = view.getAppender(Sale.TYPE);
        List<Glob> sales = List.of(
                Sale.TYPE.instantiate().set(Sale.REGION, "eu").set(Sale.PRODUCT, "pen").set(Sale.AMOUNT, 1.0),
                Sale.TYPE.instantiate().set(Sale.REGION, "eu").set(Sale.PRODUCT, "pen").set(Sale.AMOUNT, 2.0),
                Sale.TYPE.instantiate().set(Sale.REGION, "us").set(Sale.PRODUCT, "pencil").set(Sale.AMOUNT, 5.0));
        sales.forEach(appender::add);
        appender.complete();

        Glob result = view.toGlob();
        String json = GSonUtils.encode(result, false);
        assertTrue(json, json.contains("\"nodeName\":\"root\""));
        assertTrue(json, json.contains("\"name\":\"eu\""));
        assertTrue(json, json.contains("\"name\":\"us\""));
        assertTrue(json, json.contains("\"total\":3.0"));   // 1.0 + 2.0 aggregated under eu/pen
        assertTrue(json, json.contains("\"total\":5.0"));
    }

    @Test
    public void dictionaryListsTheDimensions() {
        ViewEngine viewEngine = new ViewEngineImpl();
        Glob dictionary = viewEngine.createDictionary(Sale.TYPE);
        Glob[] breakdowns = dictionary.get(DictionaryType.breakdowns);
        List<String> names = Arrays.stream(breakdowns).map(b -> b.get(SimpleBreakdown.fieldName)).collect(Collectors.toList());
        assertTrue(names.toString(), names.contains("region"));
        assertTrue(names.toString(), names.contains("product"));
        assertTrue(names.toString(), names.contains("amount"));
    }
}
