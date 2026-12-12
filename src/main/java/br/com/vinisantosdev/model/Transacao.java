package br.com.vinisantosdev.model;

import br.com.vinisantosdev.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public class Transacao {
    private UUID id;
    private TransactionType tipo;
    private BigDecimal quantidadeBTC;
    private BigDecimal valorBRL;
    private BigDecimal precoUnitario;
    private BigDecimal taxas;
    private LocalDateTime data;
    private String descricao;
    private String arquivoOrigem;

    // Constructor para novas transações
    public Transacao(TransactionType tipo, BigDecimal quantidadeBTC, BigDecimal valorBRL,
                     BigDecimal taxas, LocalDateTime data, String descricao, String arquivoOrigem) {
        this.id = UUID.randomUUID();
        this.tipo = tipo;
        this.quantidadeBTC = quantidadeBTC;
        this.valorBRL = valorBRL;
        this.taxas = taxas;
        this.data = data;
        this.descricao = descricao;
        this.arquivoOrigem = arquivoOrigem;

        // Calcular preço unitário automaticamente
        if (quantidadeBTC != null && quantidadeBTC.compareTo(BigDecimal.ZERO) > 0) {
            this.precoUnitario = valorBRL.divide(quantidadeBTC, 8, BigDecimal.ROUND_HALF_UP);
        } else {
            this.precoUnitario = BigDecimal.ZERO;
        }
    }

    // Constructor vazio
    public Transacao() {}

    // GETTERS
    public UUID getId() { return id; }
    public TransactionType getTipo() { return tipo; }
    public BigDecimal getQuantidadeBTC() { return quantidadeBTC; }
    public BigDecimal getValorBRL() { return valorBRL; }
    public BigDecimal getPrecoUnitario() { return precoUnitario; }
    public BigDecimal getTaxas() { return taxas; }
    public LocalDateTime getData() { return data; }
    public String getDescricao() { return descricao; }
    public String getArquivoOrigem() { return arquivoOrigem; }

    // SETTERS
    public void setId(UUID id) { this.id = id; }
    public void setTipo(TransactionType tipo) { this.tipo = tipo; }
    public void setQuantidadeBTC(BigDecimal quantidadeBTC) { this.quantidadeBTC = quantidadeBTC; }
    public void setValorBRL(BigDecimal valorBRL) { this.valorBRL = valorBRL; }
    public void setPrecoUnitario(BigDecimal precoUnitario) { this.precoUnitario = precoUnitario; }
    public void setTaxas(BigDecimal taxas) { this.taxas = taxas; }
    public void setData(LocalDateTime data) { this.data = data; }
    public void setDescricao(String descricao) { this.descricao = descricao; }
    public void setArquivoOrigem(String arquivoOrigem) { this.arquivoOrigem = arquivoOrigem; }

    /**
     * Calcula o custo total (valor bruto + taxa adicional em BRL).
     * Uma taxa nula significa que nenhuma taxa adicional foi informada.
     */
    public BigDecimal getCustoTotal() {
        if (valorBRL == null) {
            return BigDecimal.ZERO;
        }
        return valorBRL.add(taxas != null ? taxas : BigDecimal.ZERO);
    }

    @Override
    public String toString() {
        return "Transacao{" +
                "id=" + id +
                ", tipo=" + tipo +
                ", quantidadeBTC=" + quantidadeBTC +
                ", valorBRL=" + valorBRL +
                ", precoUnitario=" + precoUnitario +
                ", taxas=" + taxas +
                ", data=" + data +
                ", descricao='" + descricao + '\'' +
                ", arquivoOrigem='" + arquivoOrigem + '\'' +
                '}';
    }
}
