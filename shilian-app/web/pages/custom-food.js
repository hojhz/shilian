/* 自定义食物（custom-food.html）
 * 录入 / 编辑 / 删除自己常吃的食物，每 100g 营养口径和内置库一致。
 */
(function () {
  'use strict';
  var D = window.SLD;
  if (!D) return;

  var $ = function (id) { return document.getElementById(id); };
  var qs = new URLSearchParams(location.search);
  var editId = qs.get('edit') || '';
  var backUrl = qs.get('back') || 'meal-search.html';

  var fields = ['cfNm', 'cfKcal', 'cfP', 'cfC', 'cfF', 'cfG'];
  var cat = $('cfCat');

  /* 分类下拉：跳过「常吃」 */
  (D.CATS || []).filter(function (c) { return c !== '常吃'; }).forEach(function (c) {
    var o = document.createElement('option');
    o.value = c; o.textContent = c;
    cat.appendChild(o);
  });

  var back = document.querySelector('.mp-back');
  if (back) back.href = backUrl;

  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
    });
  }

  function loadForm() {
    var f = editId ? D.customFood(editId) : null;
    $('cfNm').value = f ? f.nm : '';
    cat.value = f ? f.cat : '菜品';
    $('cfKcal').value = f ? f.kcal : '';
    $('cfP').value = f ? f.p : '';
    $('cfC').value = f ? f.c : '';
    $('cfF').value = f ? f.f : '';
    $('cfG').value = f ? f.g : 100;
    $('cfSave').textContent = f ? '保存修改' : '保存食物';
    document.title = (f ? '编辑' : '自定义') + '食物 · 食练';
  }

  function paintList() {
    var list = D.customFoods();
    var sec = $('cfListSec');
    if (!list.length) { sec.hidden = true; return; }
    sec.hidden = false;
    $('cfCount').textContent = list.length + ' 个';
    $('cfList').innerHTML = list.map(function (f) {
      return '<div class="row cf-row" data-id="' + esc(f.id) + '">' +
        '<span class="grow"><span class="nm">' + esc(f.nm) + '</span>' +
        '<span class="sub">' + esc(f.cat) + ' · 每 100g ' + Math.round(f.kcal) + ' kcal</span></span>' +
        '<button class="cf-edit" type="button" data-edit="' + esc(f.id) + '">编辑</button>' +
        '<button class="cf-del" type="button" data-del="' + esc(f.id) + '" aria-label="删除">' +
        '<svg class="icon" aria-hidden="true"><use href="icons.svg#ic-tabler-trash-outline"/></svg></button></div>';
    }).join('');
  }

  $('cfSave').addEventListener('click', function () {
    var nm = $('cfNm').value.trim();
    if (!nm) { window.toast && toast('先填个名字'); $('cfNm').focus(); return; }
    var kcal = Number($('cfKcal').value);
    if (!isFinite(kcal) || kcal < 0) { window.toast && toast('热量填数字'); $('cfKcal').focus(); return; }
    try {
      D.saveFood({
        id: editId || undefined, nm: nm, cat: cat.value,
        kcal: kcal, p: Number($('cfP').value) || 0, c: Number($('cfC').value) || 0,
        f: Number($('cfF').value) || 0, g: Number($('cfG').value) || 100
      });
    } catch (e) { window.toast && toast(e.message); return; }
    window.toast && toast(editId ? '改好了' : '已加入，搜索里能找到了');
    editId = '';
    loadForm();
    paintList();
  });

  document.addEventListener('click', function (e) {
    var ed = e.target.closest('[data-edit]');
    if (ed) {
      editId = ed.dataset.edit;
      loadForm();
      window.scrollTo({ top: 0, behavior: 'smooth' });
      return;
    }
    var del = e.target.closest('[data-del]');
    if (del) {
      var f = D.customFood(del.dataset.del);
      if (!f || !(window.confirm ? confirm('删掉「' + f.nm + '」？已记的餐不受影响。') : 1)) return;
      D.removeFood(f.id);
      if (editId === f.id) { editId = ''; loadForm(); }
      paintList();
      window.toast && toast('已删除');
    }
  });

  loadForm();
  paintList();
})();
