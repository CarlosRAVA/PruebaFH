package com.proyecto.servicios.entity.mongo;

import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "cat_products")
public class CatProductMongo {
    @Id
    private String id;
    private String productId;
    private String name;
    private ProductStatusEnum status;

    private String idServicio;
    private String servicio;
    private String idProducto;
    private String nombreProducto;
    private String precio;
    private String tipoFront;
    private String tipoReferencia;
    private String idCatTipoServicio;
    private String legend;
    private Boolean hasDigitoVerificador;
    private Boolean showAyuda;
    private String urlLogo;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getProductId() { return productId; }
    public void setProductId(String productId) { this.productId = productId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public ProductStatusEnum getStatus() { return status; }
    public void setStatus(ProductStatusEnum status) { this.status = status; }

    public String getIdServicio() { return idServicio; }
    public void setIdServicio(String idServicio) { this.idServicio = idServicio; }

    public String getServicio() { return servicio; }
    public void setServicio(String servicio) { this.servicio = servicio; }

    public String getIdProducto() { return idProducto; }
    public void setIdProducto(String idProducto) { this.idProducto = idProducto; }

    public String getNombreProducto() { return nombreProducto; }
    public void setNombreProducto(String nombreProducto) { this.nombreProducto = nombreProducto; }

    public String getPrecio() { return precio; }
    public void setPrecio(String precio) { this.precio = precio; }

    public String getTipoFront() { return tipoFront; }
    public void setTipoFront(String tipoFront) { this.tipoFront = tipoFront; }

    public String getTipoReferencia() { return tipoReferencia; }
    public void setTipoReferencia(String tipoReferencia) { this.tipoReferencia = tipoReferencia; }

    public String getIdCatTipoServicio() { return idCatTipoServicio; }
    public void setIdCatTipoServicio(String idCatTipoServicio) { this.idCatTipoServicio = idCatTipoServicio; }

    public String getLegend() { return legend; }
    public void setLegend(String legend) { this.legend = legend; }

    public Boolean getHasDigitoVerificador() { return hasDigitoVerificador; }
    public void setHasDigitoVerificador(Boolean hasDigitoVerificador) { this.hasDigitoVerificador = hasDigitoVerificador; }

    public Boolean getShowAyuda() { return showAyuda; }
    public void setShowAyuda(Boolean showAyuda) { this.showAyuda = showAyuda; }

    public String getUrlLogo() { return urlLogo; }
    public void setUrlLogo(String urlLogo) { this.urlLogo = urlLogo; }
}
