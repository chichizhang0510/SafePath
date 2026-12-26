/**
 * ETL Upload Module
 * Handles file upload for historical crime data and real-time 911 data
 */

// Wait for DOM to be ready
document.addEventListener('DOMContentLoaded', () => {
    initETL();
});

let selectedDataType = null;
let selectedFile = null;

function initETL() {
    const etlBtn = document.getElementById('etl-btn');
    const modal = document.getElementById('etl-modal');
    const closeBtn = document.getElementById('etl-close-btn');
    const optionBtns = document.querySelectorAll('.etl-option-btn');
    const backBtn = document.getElementById('etl-back-btn');
    const fileDropZone = document.getElementById('etl-file-drop');
    const fileInput = document.getElementById('etl-file-input');
    const uploadBtn = document.getElementById('etl-upload-btn');
    const doneBtn = document.getElementById('etl-done-btn');

    // Open modal
    etlBtn.addEventListener('click', () => {
        modal.classList.add('active');
        showView('options');
    });

    // Close modal
    closeBtn.addEventListener('click', closeModal);
    modal.addEventListener('click', (e) => {
        if (e.target === modal) {
            closeModal();
        }
    });

    // Select data type
    optionBtns.forEach(btn => {
        btn.addEventListener('click', () => {
            selectedDataType = btn.dataset.type;
            showUploadView();
        });
    });

    // Back to options
    backBtn.addEventListener('click', () => {
        showView('options');
        resetUpload();
    });

    // File drop zone click
    fileDropZone.addEventListener('click', () => {
        fileInput.click();
    });

    // File input change
    fileInput.addEventListener('change', (e) => {
        if (e.target.files.length > 0) {
            handleFileSelect(e.target.files[0]);
        }
    });

    // Drag and drop
    fileDropZone.addEventListener('dragover', (e) => {
        e.preventDefault();
        fileDropZone.classList.add('drag-over');
    });

    fileDropZone.addEventListener('dragleave', () => {
        fileDropZone.classList.remove('drag-over');
    });

    fileDropZone.addEventListener('drop', (e) => {
        e.preventDefault();
        fileDropZone.classList.remove('drag-over');
        if (e.dataTransfer.files.length > 0) {
            handleFileSelect(e.dataTransfer.files[0]);
        }
    });

    // Upload button
    uploadBtn.addEventListener('click', () => {
        if (selectedFile) {
            uploadFile();
        }
    });

    // Done button
    doneBtn.addEventListener('click', closeModal);
}

function showView(viewName) {
    const views = ['options', 'upload', 'loading', 'result'];
    views.forEach(view => {
        const element = document.getElementById(`etl-${view}`);
        if (element) {
            element.style.display = view === viewName ? 'flex' : 'none';
        }
    });
}

function showUploadView() {
    const titles = {
        'spd-crime': 'Upload Historical Crime Data',
        'realtime-911': 'Upload Real-Time 911 Data'
    };
    document.getElementById('etl-upload-title').textContent = titles[selectedDataType] || 'Upload File';
    showView('upload');
}

function handleFileSelect(file) {
    if (!file.name.endsWith('.csv')) {
        alert('Please select a CSV format file');
        return;
    }

    selectedFile = file;
    
    // Show file info
    document.getElementById('etl-file-info').style.display = 'block';
    document.getElementById('etl-file-name').textContent = file.name;
    document.getElementById('etl-file-size').textContent = formatFileSize(file.size);
    
    // Enable upload button
    document.getElementById('etl-upload-btn').disabled = false;
}

function formatFileSize(bytes) {
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(2) + ' KB';
    return (bytes / (1024 * 1024)).toFixed(2) + ' MB';
}

async function uploadFile() {
    showView('loading');

    const formData = new FormData();
    formData.append('file', selectedFile);

    const endpoint = window.APP_CONTEXT + `/etl/${selectedDataType}`;

    try {
        console.log('🚀 Uploading file to:', endpoint);
        const response = await fetch(endpoint, {
            method: 'POST',
            body: formData
        });

        const result = await response.json();
        console.log('✅ Upload result:', result);

        if (response.ok && result.status === 'SUCCESS') {
            showSuccessResult(result);
        } else {
            showErrorResult(result);
        }
    } catch (error) {
        console.error('❌ Upload error:', error);
        showErrorResult({ error: error.message });
    }
}

function showSuccessResult(result) {
    showView('result');
    
    document.getElementById('etl-result-icon').textContent = '✅';
    document.getElementById('etl-result-title').textContent = 'Upload Successful!';
    
    const stats = document.getElementById('etl-result-stats');
    stats.innerHTML = `
        <div class="etl-stat-row">
            <span class="etl-stat-label">Data Type</span>
            <span class="etl-stat-value">${getDataTypeName(result.dataType)}</span>
        </div>
        <div class="etl-stat-row">
            <span class="etl-stat-label">Total Rows</span>
            <span class="etl-stat-value">${result.totalRows.toLocaleString()}</span>
        </div>
        <div class="etl-stat-row">
            <span class="etl-stat-label">Successfully Inserted</span>
            <span class="etl-stat-value success">${result.insertedRows ? result.insertedRows.toLocaleString() : (result.validRows || 0).toLocaleString()}</span>
        </div>
        ${result.duplicateRows ? `
        <div class="etl-stat-row">
            <span class="etl-stat-label">Duplicate Rows</span>
            <span class="etl-stat-value warning">${result.duplicateRows.toLocaleString()}</span>
        </div>` : ''}
        ${result.invalidRows ? `
        <div class="etl-stat-row">
            <span class="etl-stat-label">Invalid Rows</span>
            <span class="etl-stat-value error">${result.invalidRows.toLocaleString()}</span>
        </div>` : ''}
        ${result.newDataRate ? `
        <div class="etl-stat-row">
            <span class="etl-stat-label">New Data Rate</span>
            <span class="etl-stat-value success">${result.newDataRate}</span>
        </div>` : ''}
        ${result.processSuccessRate ? `
        <div class="etl-stat-row">
            <span class="etl-stat-label">Process Success Rate</span>
            <span class="etl-stat-value success">${result.processSuccessRate}</span>
        </div>` : ''}
    `;
}

function showErrorResult(result) {
    showView('result');
    
    document.getElementById('etl-result-icon').textContent = '❌';
    document.getElementById('etl-result-title').textContent = 'Upload Failed';
    
    const stats = document.getElementById('etl-result-stats');
    stats.innerHTML = `
        <div class="etl-stat-row">
            <span class="etl-stat-label">Error Message</span>
            <span class="etl-stat-value error">${escapeHtml(result.error || 'Unknown error')}</span>
        </div>
    `;
}

function escapeHtml(value) {
    if (value == null) return "";
    return String(value)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}

function getDataTypeName(dataType) {
    const names = {
        'spd-crime': 'SPD Historical Crime Data',
        'realtime-911': 'Real-Time 911 Data',
        'street-segments': 'Street Segments Data'
    };
    return names[dataType] || dataType;
}

function resetUpload() {
    selectedFile = null;
    document.getElementById('etl-file-input').value = '';
    document.getElementById('etl-file-info').style.display = 'none';
    document.getElementById('etl-upload-btn').disabled = true;
}

function closeModal() {
    document.getElementById('etl-modal').classList.remove('active');
    setTimeout(() => {
        showView('options');
        resetUpload();
        selectedDataType = null;
    }, 300);
}

console.log('📁 ETL module loaded');

