// Loads Mine.java and shows it with line numbers, plus a copy button.

(function () {
  var gutter = document.getElementById('gutter');
  var codeOut = document.getElementById('source-code-inner');
  var meta = document.getElementById('source-meta');
  var errorBox = document.getElementById('source-error');
  var copyBtn = document.getElementById('copy-src');
  var srcUrl = 'download/Mine.java';
  var sourceText = null;

  function fail(message) {
    meta.textContent = 'Source unavailable';
    if (errorBox) {
      errorBox.hidden = false;
      errorBox.textContent = message;
    }
  }

  fetch(srcUrl, { cache: 'no-cache' })
    .then(function (res) {
      if (!res.ok) throw new Error('HTTP ' + res.status);
      return res.text();
    })
    .then(function (text) {
      sourceText = text;
      var lines = text.split('\n');
      if (lines.length && lines[lines.length - 1] === '') lines.pop();

      var codeFrag = document.createDocumentFragment();
      var gutFrag = document.createDocumentFragment();

      for (var i = 0; i < lines.length; i++) {
        var codeLine = document.createElement('span');
        codeLine.className = 'ln';
        codeLine.textContent = lines[i].length ? lines[i] : ' ';
        codeFrag.appendChild(codeLine);

        var num = document.createElement('span');
        num.className = 'gn';
        num.textContent = String(i + 1);
        gutFrag.appendChild(num);
      }

      codeOut.textContent = '';
      codeOut.appendChild(codeFrag);
      gutter.textContent = '';
      gutter.appendChild(gutFrag);

      var kb = (new Blob([text]).size / 1024).toFixed(0);
      meta.textContent = lines.length.toLocaleString() + ' lines  \u00b7  ' + kb + ' KB  \u00b7  Mine.java';
    })
    .catch(function () {
      fail('The source could not be loaded here. Use the Download button to get Mine.java.');
    });

  if (copyBtn) {
    copyBtn.addEventListener('click', function () {
      if (!sourceText) return;
      var done = function () {
        copyBtn.textContent = 'Copied';
        copyBtn.classList.add('done');
        setTimeout(function () {
          copyBtn.textContent = 'Copy source';
          copyBtn.classList.remove('done');
        }, 1600);
      };
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(sourceText).then(done, function () {
          copyBtn.textContent = 'Press Ctrl+C';
        });
      } else {
        var area = document.createElement('textarea');
        area.value = sourceText;
        document.body.appendChild(area);
        area.select();
        try { document.execCommand('copy'); done(); } catch (e) { /* ignore */ }
        document.body.removeChild(area);
      }
    });
  }
})();
