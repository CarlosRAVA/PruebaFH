package com.proyecto.servicios.service.sf;

import com.proyecto.servicios.model.sf.HistorialComprasRequest;
import com.proyecto.servicios.model.sf.HistorialPaginadoResponse;
import com.proyecto.servicios.model.sf.TransaccionConciliarRequest;
import com.proyecto.servicios.model.sf.TransaccionConsultaRequest;
import com.proyecto.servicios.model.sf.TransaccionRequest;
import com.proyecto.servicios.model.sf.TransaccionResponse;

public interface TransaccionService {

    TransaccionResponse procesarTransaccion(TransaccionRequest request);

    TransaccionResponse consultarTransaccion(TransaccionConsultaRequest request);

    TransaccionResponse conciliarTransaccion(TransaccionConciliarRequest request);

    HistorialPaginadoResponse consultarHistorial(HistorialComprasRequest request);

    TransaccionResponse reenviarTicket(TransaccionConsultaRequest request);
}
