
package com.locasport.LocaSport.Service;

import com.locasport.LocaSport.model.ArenaStatus;
import com.locasport.LocaSport.model.Quadra;
import com.locasport.LocaSport.model.Reserva;
import com.locasport.LocaSport.model.Usuario;
import com.locasport.LocaSport.repository.QuadraRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class OrcamentoPagamentoService {

    private final ReservaService reservaService;
    private final QuadraRepository quadraRepository;

    public OrcamentoPagamentoService(
            ReservaService reservaService,
            QuadraRepository quadraRepository) {

        this.reservaService = reservaService;
        this.quadraRepository = quadraRepository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> calcular(Reserva dados, Usuario usuario) {

        if (usuario == null || usuario.getId() == null) {
            throw new IllegalArgumentException(
                    "Usuário não autenticado.");
        }

        if (dados == null
                || dados.getQuadra() == null
                || dados.getQuadra().getId() == null) {
            throw new IllegalArgumentException(
                    "Informe a quadra da reserva.");
        }

        if (dados.getData() == null
                || dados.getHora_Inicio() == null
                || dados.getHora_Fim() == null
                || !dados.getHora_Fim().isAfter(dados.getHora_Inicio())) {
            throw new IllegalArgumentException(
                    "Informe a data e o período da reserva.");
        }

        Quadra quadra = quadraRepository.findById(
                dados.getQuadra().getId()
        ).orElseThrow(() -> new IllegalArgumentException(
                "Quadra não encontrada."));

        if (quadra.getStatus() != null && quadra.getStatus().getTipo() != com.locasport.LocaSport.model.QuadraStatus.Tipo.ATIVA) {
            throw new IllegalArgumentException("A quadra não está ativa.");
        }
        if (quadra.isExcluida()) {
            throw new IllegalArgumentException("Esta quadra foi excluída.");
        }

        if (quadra.getArena() == null
                || quadra.getArena().getStatus() == null
                || quadra.getArena().getStatus().getTipo()
                != ArenaStatus.Tipo.ATIVA) {
            throw new IllegalArgumentException(
                    "A arena não está ativa.");
        }

        dados.setQuadra(quadra);

        BigDecimal valorTotal = reservaService
                .calcularValorReserva(dados)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal percentualTaxa =
                quadra.getPercentualTaxaReserva();

        if (percentualTaxa == null) {
            percentualTaxa = quadra.getArena()
                    .getPercentualTaxaReserva();
        }

        if (percentualTaxa == null
                || percentualTaxa.compareTo(BigDecimal.ZERO) < 0
                || percentualTaxa.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException(
                    "O percentual da taxa de reserva não está configurado corretamente.");
        }

        BigDecimal valorTaxa = valorTotal
                .multiply(percentualTaxa)
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);

        BigDecimal valorRestante = valorTotal
                .subtract(valorTaxa)
                .setScale(2, RoundingMode.HALF_UP);

        Map<String, Object> resultado = new LinkedHashMap<>();

        resultado.put("valorTotal", valorTotal);
        resultado.put("percentualTaxa", percentualTaxa);
        resultado.put("valorTaxa", valorTaxa);
        resultado.put("valorRestante", valorRestante);

        return resultado;
    }
}
