package com.mangavault.auth;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;

class LoginBudgetTest {
  @Test void concurrentLimitsAreConfigurable() {
    for(int limit:new int[]{3,30}){
      var budget=new LoginBudget(limit);
      long accepted=java.util.stream.IntStream.range(0,60).parallel().filter(i->{
        var request=new MockHttpServletRequest("POST","/api/login");
        request.setServletPath("/api/login");
        var response=new MockHttpServletResponse();
        try{budget.doFilter(request,response,new MockFilterChain());}
        catch(Exception failure){throw new AssertionError(failure);}
        if(response.getStatus()==200)return true;
        assertEquals(429,response.getStatus());
        assertEquals("60",response.getHeader("Retry-After"));
        return false;
      }).count();
      assertEquals(limit,accepted);
    }
  }

  @Test void onlyLoginPostsShareTheBudget() throws Exception {
    var budget = new LoginBudget(2);
    for (int i=0; i<4; i++) {
      var request = new MockHttpServletRequest(i==0?"GET":"POST", "/api/login");
      request.setServletPath("/api/login");
      var response = new MockHttpServletResponse();
      budget.doFilter(request,response,new MockFilterChain());
      assertEquals(i==3?429:200,response.getStatus());
      if(i==3) assertEquals("60",response.getHeader("Retry-After"));
    }
  }
}
