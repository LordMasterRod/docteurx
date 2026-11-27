package cd.docteurx.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final String[] originesAutorisees;

    public WebConfig(AuthInterceptor authInterceptor,
                     @Value("${docteurx.cors.origines}") String[] originesAutorisees) {
        this.authInterceptor = authInterceptor;
        this.originesAutorisees = originesAutorisees;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor).addPathPatterns("/api/**");
    }

    /** Autorise le frontend (autre domaine : Render, nginx local, XAMPP…) à appeler l'API. */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns(originesAutorisees)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*");
    }

    /**
     * ETag calculé sur le contenu des pages, scripts et styles (pas sur /api : le flux temps réel ne doit pas être mis en tampon).
     * Avec Cache-Control: no-cache, le navigateur reçoit un 304 léger tant que le fichier n'a pas changé.
     */
    @Bean
    public FilterRegistrationBean<ShallowEtagHeaderFilter> etagFichiersStatiques() {
        FilterRegistrationBean<ShallowEtagHeaderFilter> filtre = new FilterRegistrationBean<>(new ShallowEtagHeaderFilter());
        filtre.addUrlPatterns("/", "*.html", "*.js", "*.css");
        filtre.setName("etagFichiersStatiques");
        return filtre;
    }
}
