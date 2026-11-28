package dev.willowv.girltimedata.poi;

import org.jetbrains.annotations.Nullable;

/** Implemented on PoiManager by PoiManagerExemptionMixin. */
public interface PoiExemptionHolder {
    void girltimedata$setExemptions(@Nullable PoiExemptions exemptions);

    @Nullable
    PoiExemptions girltimedata$getExemptions();
}
