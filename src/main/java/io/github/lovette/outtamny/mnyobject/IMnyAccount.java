package io.github.lovette.outtamny.mnyobject;

import java.math.BigDecimal;

/**
 * Interface providing methods to access MnyAccount without causing a circular dependency.
 */
public interface IMnyAccount {
    int getId();

    String getName();

    int getRealAccountType();

    public BigDecimal getBalance();
}
