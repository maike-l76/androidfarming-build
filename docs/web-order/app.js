(function() {
  const form = document.getElementById('orderForm');
  const result = document.getElementById('result');
  const jsonOut = document.getElementById('jsonOut');
  const webhookUrl = document.getElementById('webhookUrl');
  const postBtn = document.getElementById('postBtn');
  const downloadBtn = document.getElementById('downloadBtn');
  const copyBtn = document.getElementById('copyBtn');
  const status = document.getElementById('status');

  let currentOrder = null;

  form.addEventListener('submit', function(e) {
    e.preventDefault();
    const service = document.getElementById('service').value;
    const link = document.getElementById('link').value.trim();
    const quantity = parseInt(document.getElementById('quantity').value, 10) || 0;
    if (!link) { status.textContent = 'Please enter a link.'; return; }
    if (!link.startsWith('http://') && !link.startsWith('https://')) {
      status.textContent = 'Link must start with http:// or https://';
      return;
    }

    currentOrder = {
      id: ('af' + Math.random().toString(36).slice(2, 10)).toLowerCase(),
      service: service || 'Bangladeshi Followers',
      link: link,
      quantity: quantity,
      status: 'pending',
      createdAt: new Date().toISOString()
    };
    jsonOut.textContent = JSON.stringify(currentOrder, null, 2);
    result.style.display = 'block';
    status.textContent = 'Order ready. Copy the JSON or post to a webhook.';
    status.style.color = '#38bdf8';
    form.reset();
    document.getElementById('service').value = 'Bangladeshi Followers';
  });

  copyBtn.addEventListener('click', function() {
    if (!currentOrder) return;
    navigator.clipboard.writeText(jsonOut.textContent).then(function() {
      const old = copyBtn.textContent;
      copyBtn.textContent = 'Copied!';
      setTimeout(function() { copyBtn.textContent = old; }, 1400);
    });
  });

  postBtn.addEventListener('click', function() {
    if (!currentOrder) return;
    const url = webhookUrl.value.trim();
    if (!url) { status.textContent = 'Enter a webhook URL first.'; status.style.color = '#ef4444'; return; }
    postBtn.disabled = true;
    postBtn.textContent = 'Posting...';
    fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(currentOrder)
    }).then(function(r) {
      postBtn.disabled = false;
      postBtn.textContent = 'Post to webhook';
      if (r.ok) { status.textContent = 'Order posted to webhook.'; status.style.color = '#22c55e'; }
      else { status.textContent = 'Webhook returned ' + r.status; status.style.color = '#ef4444'; }
    }).catch(function(err) {
      postBtn.disabled = false;
      postBtn.textContent = 'Post to webhook';
      status.textContent = 'Webhook error: ' + err.message;
      status.style.color = '#ef4444';
    });
  });

  downloadBtn.addEventListener('click', function() {
    if (!currentOrder) return;
    const blob = new Blob([jsonOut.textContent], { type: 'application/json' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = 'order-' + currentOrder.id + '.json';
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(a.href);
    status.textContent = 'orders.json downloaded. Upload it to your GitHub Pages site as orders.json.';
    status.style.color = '#38bdf8';
  });

  document.getElementById('resetBtn').addEventListener('click', function() {
    form.reset();
    document.getElementById('service').value = 'Bangladeshi Followers';
    result.style.display = 'none';
    currentOrder = null;
    status.textContent = '';
  });
})();
