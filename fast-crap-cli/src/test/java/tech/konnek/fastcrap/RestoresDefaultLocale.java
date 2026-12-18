package tech.konnek.fastcrap;

import org.junit.jupiter.api.extension.*;

import java.util.Locale;

/** Puts the default locale back after each test, so a test may set it without a try/finally of its own. */
public final class RestoresDefaultLocale implements BeforeEachCallback, AfterEachCallback {

    private static final ExtensionContext.Namespace LOCALE = ExtensionContext.Namespace.create(
            RestoresDefaultLocale.class);

    @Override
    public void beforeEach(ExtensionContext context) {
        context.getStore(LOCALE).put(Locale.class, Locale.getDefault());
    }

    @Override
    public void afterEach(ExtensionContext context) {
        Locale.setDefault(context.getStore(LOCALE).get(Locale.class, Locale.class));
    }
}
