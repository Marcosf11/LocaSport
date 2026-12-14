package com.locasport.LocaSport.Service;

import java.math.BigDecimal;

final class CapacidadeMonetaria {
    private CapacidadeMonetaria() {
    }

    static boolean cabeEmDecimalDeCentavos(BigDecimal valor, int precisao) {
        if (valor.signum() == 0) {
            return true;
        }
        long digitosInteiros = (long) valor.precision() - valor.scale();
        return digitosInteiros <= precisao - 2 && valor.stripTrailingZeros().scale() <= 2;
    }
}
