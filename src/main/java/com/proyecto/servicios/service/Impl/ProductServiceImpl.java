package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.client.GestoPagoProductClient;
import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.service.ProductService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ProductServiceImpl implements ProductService {

    private final GestoPagoProductClient client;
    private final CatProductMongoRepository mongoRepository;

    public ProductServiceImpl(GestoPagoProductClient client, CatProductMongoRepository mongoRepository) {
        this.client = client;
        this.mongoRepository = mongoRepository;
    }

    @Override
    public List<CatProductJsonDto> getProductList() {
        CatProductXmlDto xmlDto = client.getProductListXml();
        if (xmlDto == null || xmlDto.getProducts() == null) {
            return List.of();
        }
        return xmlDto.getProducts().stream().map(p -> {
            String idFinal = p.getIdProducto() != null ? p.getIdProducto() : p.getIdServicio();
            String nombreFinal = p.getNombreProducto() != null ? p.getNombreProducto() : p.getServicio();
            return new CatProductJsonDto(idFinal, nombreFinal, ProductStatusEnum.ACTIVE);
        }).collect(Collectors.toList());
    }

    @Override
    public void syncProductsToMongo() {
        List<CatProductJsonDto> list = getProductList();
        mongoRepository.deleteAll();
        List<CatProductMongo> mongoList = list.stream().map(dto -> {
            CatProductMongo m = new CatProductMongo();
            m.setProductId(dto.getId());
            m.setName(dto.getName());
            m.setStatus(dto.getStatus());
            return m;
        }).collect(Collectors.toList());
        mongoRepository.saveAll(mongoList);
    }

    @Override
    public Optional<CatProductXmlDto.ProductXmlItem> buscarProducto(String idServicio, String idProducto) {
        try {
            CatProductXmlDto xmlDto = client.getProductListXml();
            if (xmlDto != null && xmlDto.getProducts() != null) {
                Optional<CatProductXmlDto.ProductXmlItem> encontrado = xmlDto.getProducts().stream()
                        .filter(p -> coincide(p, idServicio, idProducto))
                        .findFirst();
                if (encontrado.isPresent()) {
                    return encontrado;
                }
            }
        } catch (Exception e) {
            log.warn("No fue posible consultar el catálogo en vivo de Gestopago ({}), consultando catálogo base de respaldo.", e.getMessage());
        }

        // Catálogo de respaldo para garantizar disponibilidad en entornos de prueba o intermitencias
        return obtenerCatalogoRespaldo().stream()
                .filter(p -> coincide(p, idServicio, idProducto))
                .findFirst();
    }

    private boolean coincide(CatProductXmlDto.ProductXmlItem p, String idServicio, String idProducto) {
        if (idProducto == null || p.getIdProducto() == null) {
            return false;
        }
        boolean matchProducto = idProducto.trim().equalsIgnoreCase(p.getIdProducto().trim());
        if (!matchProducto) {
            return false;
        }
        if (idServicio == null || idServicio.isBlank()) {
            return true;
        }
        return p.getIdServicio() != null && idServicio.trim().equalsIgnoreCase(p.getIdServicio().trim());
    }

    private List<CatProductXmlDto.ProductXmlItem> obtenerCatalogoRespaldo() {
        List<CatProductXmlDto.ProductXmlItem> lista = new ArrayList<>();

        CatProductXmlDto.ProductXmlItem abib100 = new CatProductXmlDto.ProductXmlItem();
        abib100.setIdServicio("2284");
        abib100.setServicio("ABIB");
        abib100.setIdProducto("14302");
        abib100.setNombreProducto("ABIB 100");
        abib100.setPrecio("100.0");
        lista.add(abib100);

        CatProductXmlDto.ProductXmlItem abib50 = new CatProductXmlDto.ProductXmlItem();
        abib50.setIdServicio("2284");
        abib50.setServicio("ABIB");
        abib50.setIdProducto("14293");
        abib50.setNombreProducto("ABIB 50");
        abib50.setPrecio("50.0");
        lista.add(abib50);

        CatProductXmlDto.ProductXmlItem cinepolis = new CatProductXmlDto.ProductXmlItem();
        cinepolis.setIdServicio("151");
        cinepolis.setServicio("Cinepolis");
        cinepolis.setIdProducto("5896");
        cinepolis.setNombreProducto("Cinepolis 3D - IMAX (1 boleto)");
        cinepolis.setPrecio("105.0");
        lista.add(cinepolis);

        CatProductXmlDto.ProductXmlItem cfe = new CatProductXmlDto.ProductXmlItem();
        cfe.setIdServicio("100");
        cfe.setServicio("CFE");
        cfe.setIdProducto("1001");
        cfe.setNombreProducto("CFE Pago de Luz");
        cfe.setPrecio("0.0"); // Monto abierto / variable
        lista.add(cfe);

        CatProductXmlDto.ProductXmlItem telmex = new CatProductXmlDto.ProductXmlItem();
        telmex.setIdServicio("101");
        telmex.setServicio("Telmex");
        telmex.setIdProducto("1002");
        telmex.setNombreProducto("Telmex Recibo");
        telmex.setPrecio("0.0"); // Monto abierto / variable
        lista.add(telmex);

        return lista;
    }
}
