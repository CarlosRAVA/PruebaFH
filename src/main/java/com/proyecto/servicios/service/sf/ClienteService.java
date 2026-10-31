package com.proyecto.servicios.service.sf;

import com.proyecto.servicios.model.sf.ClienteEmailRequest;
import com.proyecto.servicios.model.sf.ClienteRequest;
import com.proyecto.servicios.model.sf.ClienteResponse;
import com.proyecto.servicios.model.sf.ClienteSearchRequest;
import com.proyecto.servicios.model.sf.ClienteUpdateRequest;

import java.util.List;

public interface ClienteService {
    ClienteResponse registrarCliente(ClienteRequest request);
    List<ClienteResponse> buscarClientes(ClienteSearchRequest request);
    ClienteResponse actualizarCliente(ClienteUpdateRequest request);
    void bajaLogica(ClienteEmailRequest request);
    void bajaLogica(Long id);

    ClienteResponse consultarPorId(Long id);
    ClienteResponse actualizarParcial(Long id, ClienteUpdateRequest request);
    List<ClienteResponse> consultarTodos();
    List<ClienteResponse> buscarPorNombre(String nombre);
    List<ClienteResponse> buscarPorApellidoPaterno(String apellidoPaterno);
    List<ClienteResponse> buscarPorApellidoMaterno(String apellidoMaterno);
    ClienteResponse consultarPorCurp(String curp);
    ClienteResponse consultarPorRfc(String rfc);
    ClienteResponse consultarPorCorreo(String correo);
    List<ClienteResponse> consultarActivos();
    List<ClienteResponse> consultarPorRangoFechas(java.time.LocalDateTime start, java.time.LocalDateTime end);
}
