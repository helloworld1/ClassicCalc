package org.liberty.android.classiccalc.engine.cc12c;

import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStack;

/**
 * Shared financial/calendar state contract implemented by both {@link State12C} and
 * {@link org.liberty.android.classiccalc.engine.cc12cp.State12CP}, enabling 100% shared TVM,
 * amortization, simple interest, cash flow ({@code NPV/IRR}), bond, depreciation, and date logic.
 */
public interface FinancialState12C {

    VoyagerStack getStack();

    VoyagerBcd getTvmN();

    void setTvmN(VoyagerBcd n);

    VoyagerBcd getTvmI();

    void setTvmI(VoyagerBcd i);

    VoyagerBcd getTvmPv();

    void setTvmPv(VoyagerBcd pv);

    VoyagerBcd getTvmPmt();

    void setTvmPmt(VoyagerBcd pmt);

    VoyagerBcd getTvmFv();

    void setTvmFv(VoyagerBcd fv);

    boolean isBeginMode();

    boolean isDmyMode();

    boolean isCompoundOddPeriodC();

    boolean isCommaDecimal();

    boolean isSciMode();

    int getFixDigits();

    void setTvmSolveReady(boolean ready);

    void setDateDisplayOverride(String display);

    int getAvailableRegisters();

    int getMaxCashFlowIndex();

    boolean canStoreCashFlow(int j);

    boolean canSolveCashFlows(int count);

    VoyagerBcd getCashFlow(int j);

    void setCashFlow(int j, VoyagerBcd val);

    int getNj(int j);

    void setNj(int j, int count);
}
