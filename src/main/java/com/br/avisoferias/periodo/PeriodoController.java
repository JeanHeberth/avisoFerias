package com.br.avisoferias.periodo;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class PeriodoController {

    private static final String PARA_A_LISTA = "redirect:/";

    private final PeriodoService service;

    public PeriodoController(PeriodoService service) {
        this.service = service;
    }

    @GetMapping("/")
    public String listar(Model model) {
        model.addAttribute("periodos", service.listar());
        return "periodos/lista";
    }

    @PostMapping("/periodos")
    public String cadastrar(@RequestParam(defaultValue = "") String dataInicio, Model model,
            RedirectAttributes redirect, HttpServletResponse response) {
        try {
            service.cadastrar(dataInicio);
        } catch (PeriodoRecusadoException e) {
            recusar(e, dataInicio, model, response);
            return listar(model);
        }
        redirect.addFlashAttribute("sucesso", "Período cadastrado.");
        return PARA_A_LISTA;
    }

    @GetMapping("/periodos/{id}/editar")
    public String formularioDeEdicao(@PathVariable String id, Model model) {
        Periodo periodo = service.buscar(id);
        model.addAttribute("periodo", periodo);
        model.addAttribute("dataInformada", periodo.dataInicio().toString());
        return "periodos/editar";
    }

    @PostMapping("/periodos/{id}")
    public String editar(@PathVariable String id, @RequestParam(defaultValue = "") String dataInicio,
            Model model, RedirectAttributes redirect, HttpServletResponse response) {
        try {
            service.editar(id, dataInicio);
        } catch (PeriodoRecusadoException e) {
            recusar(e, dataInicio, model, response);
            model.addAttribute("periodo", service.buscar(id));
            return "periodos/editar";
        }
        redirect.addFlashAttribute("sucesso", "Período atualizado.");
        return PARA_A_LISTA;
    }

    @PostMapping("/periodos/{id}/excluir")
    public String excluir(@PathVariable String id, RedirectAttributes redirect) {
        service.excluir(id);
        redirect.addFlashAttribute("sucesso", "Período excluído.");
        return PARA_A_LISTA;
    }

    @ExceptionHandler(PeriodoNaoEncontradoException.class)
    public String naoEncontrado(PeriodoNaoEncontradoException e, RedirectAttributes redirect) {
        redirect.addFlashAttribute("erro", e.getMessage());
        return PARA_A_LISTA;
    }

    private static void recusar(PeriodoRecusadoException e, String dataInformada, Model model,
            HttpServletResponse response) {
        response.setStatus(HttpStatus.UNPROCESSABLE_CONTENT.value());
        model.addAttribute("erro", e.getMessage());
        model.addAttribute("dataInformada", dataInformada);
    }
}
