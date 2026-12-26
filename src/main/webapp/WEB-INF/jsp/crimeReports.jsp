<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html>
<head><title>SafePath Crime Reports</title></head>
<body>
<h1>Crime reports</h1>
<table border="1">
  <tr><th>Report</th><th>When</th><th>Precinct</th><th>Neighborhood</th></tr>
  <c:forEach var="r" items="${reports}">
    <tr>
      <td><c:out value="${r.reportNumber}"/></td>
      <td><c:out value="${r.reportDatetime}"/></td>
      <td><c:out value="${r.precinct}"/></td>
      <td><c:out value="${r.mcppNeighborhood}"/></td>
    </tr>
  </c:forEach>
</table>
</body>
</html>
