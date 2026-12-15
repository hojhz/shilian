(function(){
  var as = Array.from(document.querySelectorAll('a[href]'));
  var dated = as.filter(function(a){ return (a.getAttribute('href')||'').indexOf('meal-log.html?date=') === 0; });
  return JSON.stringify({
    url: location.href,
    stack: SLNav.stack(),
    datedCount: dated.length,
    hrefs: dated.slice(0,5).map(function(a){return a.getAttribute('href');})
  });
})()
